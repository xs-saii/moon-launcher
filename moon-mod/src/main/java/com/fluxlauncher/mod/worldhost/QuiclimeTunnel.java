package com.fluxlauncher.mod.worldhost;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import io.netty.bootstrap.Bootstrap;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.DatagramChannel;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioDatagramChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.codec.ByteToMessageCodec;
import io.netty.incubator.codec.quic.QuicChannel;
import io.netty.incubator.codec.quic.QuicClientCodecBuilder;
import io.netty.incubator.codec.quic.QuicSslContext;
import io.netty.incubator.codec.quic.QuicSslContextBuilder;
import io.netty.incubator.codec.quic.QuicStreamChannel;
import io.netty.incubator.codec.quic.QuicStreamType;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Built-in QUIC reverse-tunnel client speaking the open-source e4mc quiclime protocol
 * (MIT License, Copyright (c) 2024 Skye / vgskye/e4mc-minecraft-architectury).
 * Connects to broker.e4mc.link, requests a temporary public domain, and proxies
 * each incoming QUIC stream directly to the local singleplayer LAN port (127.0.0.1:lanPort).
 */
public final class QuiclimeTunnel {
    private static final String BROKER_URL = "https://broker.e4mc.link/getBestRelay";
    private static final Gson GSON = new Gson();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(6))
            .build();

    private final int lanPort;
    private final Consumer<String> onDomainReady;
    private final Consumer<String> onError;

    private volatile boolean stopped = false;
    private EventLoopGroup group;
    private DatagramChannel datagramChannel;
    private QuicChannel quicChannel;

    public QuiclimeTunnel(int lanPort, Consumer<String> onDomainReady, Consumer<String> onError) {
        this.lanPort = lanPort;
        this.onDomainReady = onDomainReady;
        this.onError = onError;
    }

    public void startAsync() {
        Thread t = new Thread(this::startInternal, "Moon-QuiclimeTunnel");
        t.setDaemon(true);
        t.start();
    }

    private void startInternal() {
        try {
            RelayInfo relay = fetchBestRelay();
            if (stopped) return;

            group = new NioEventLoopGroup(2, r -> {
                Thread th = new Thread(r, "Moon-QuiclimeIO");
                th.setDaemon(true);
                return th;
            });

            QuicSslContext sslContext = QuicSslContextBuilder.forClient()
                    .applicationProtocols("quiclime")
                    .build();

            var codec = new QuicClientCodecBuilder()
                    .sslContext(sslContext)
                    .sslEngineProvider(ch -> sslContext.newEngine(ch.alloc(), relay.host, relay.port))
                    .initialMaxStreamsBidirectional(512)
                    .maxIdleTimeout(15, TimeUnit.SECONDS)
                    .initialMaxData(4611686018427387903L)
                    .initialMaxStreamDataBidirectionalRemote(1250000)
                    .initialMaxStreamDataBidirectionalLocal(1250000)
                    .initialMaxStreamDataUnidirectional(1250000)
                    .build();

            ChannelFuture bindFuture = new Bootstrap()
                    .group(group)
                    .channel(NioDatagramChannel.class)
                    .handler(codec)
                    .bind(0)
                    .sync();
            datagramChannel = (DatagramChannel) bindFuture.channel();

            QuicChannel.newBootstrap(datagramChannel)
                    .streamHandler(new ChannelInitializer<QuicStreamChannel>() {
                        @Override
                        protected void initChannel(QuicStreamChannel stream) {
                            bridgeStreamToLan(stream);
                        }
                    })
                    .handler(new ChannelInboundHandlerAdapter() {
                        @Override
                        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
                            if (!stopped) onError.accept("Relay error: " + safeMsg(cause));
                        }

                        @Override
                        public void channelInactive(ChannelHandlerContext ctx) {
                            if (!stopped) onError.accept("Relay disconnected.");
                        }
                    })
                    .remoteAddress(new InetSocketAddress(InetAddress.getByName(relay.host), relay.port))
                    .connect()
                    .addListener(cf -> {
                        if (!cf.isSuccess()) {
                            if (!stopped) onError.accept("Could not connect to relay: " + safeMsg(cf.cause()));
                            return;
                        }
                        quicChannel = (QuicChannel) cf.getNow();
                        openControlStream(quicChannel);
                    });
        } catch (Throwable t) {
            if (!stopped) onError.accept("Tunnel failed: " + safeMsg(t));
            stop();
        }
    }

    private void openControlStream(QuicChannel qc) {
        qc.createStream(QuicStreamType.BIDIRECTIONAL, new ChannelInitializer<QuicStreamChannel>() {
            @Override
            protected void initChannel(QuicStreamChannel ch) {
                ch.pipeline().addLast(new ControlCodec(), new SimpleChannelInboundHandler<JsonObject>() {
                    @Override
                    protected void channelRead0(ChannelHandlerContext ctx, JsonObject json) {
                        if (json.has("kind") && "domain_assignment_complete".equals(json.get("kind").getAsString())) {
                            String domain = json.has("domain") ? json.get("domain").getAsString() : "";
                            if (!domain.isEmpty() && !stopped) {
                                onDomainReady.accept(domain);
                            }
                        }
                    }

                    @Override
                    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
                        if (!stopped) onError.accept("Control stream error: " + safeMsg(cause));
                    }
                });
            }
        }).addListener(f -> {
            if (!f.isSuccess()) {
                if (!stopped) onError.accept("Control stream failed: " + safeMsg(f.cause()));
                return;
            }
            QuicStreamChannel ctrl = (QuicStreamChannel) f.getNow();
            JsonObject req = new JsonObject();
            req.addProperty("kind", "request_domain_assignment");
            ctrl.writeAndFlush(req);
            qc.closeFuture().addListener(ignored -> {
                if (datagramChannel != null) datagramChannel.close();
            });
        });
    }

    private void bridgeStreamToLan(QuicStreamChannel quicStream) {
        quicStream.config().setAutoRead(false);
        Bootstrap tcp = new Bootstrap()
                .group(quicStream.eventLoop().parent() != null ? group : quicStream.eventLoop())
                .channel(NioSocketChannel.class)
                .handler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel local) {
                        local.pipeline().addLast(new ForwardHandler(quicStream));
                    }
                });
        tcp.connect("127.0.0.1", lanPort).addListener((ChannelFuture cf) -> {
            if (!cf.isSuccess()) {
                quicStream.close();
                return;
            }
            Channel local = cf.channel();
            quicStream.pipeline().addLast(new ForwardHandler(local));
            quicStream.config().setAutoRead(true);
            quicStream.read();
        });
    }

    public void stop() {
        stopped = true;
        try {
            if (quicChannel != null) quicChannel.close();
        } catch (Throwable ignored) {}
        try {
            if (datagramChannel != null) datagramChannel.close();
        } catch (Throwable ignored) {}
        try {
            if (group != null) group.shutdownGracefully(0, 1, TimeUnit.SECONDS);
        } catch (Throwable ignored) {}
        quicChannel = null;
        datagramChannel = null;
        group = null;
    }

    private static RelayInfo fetchBestRelay() throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(BROKER_URL))
                .timeout(Duration.ofSeconds(6))
                .header("Accept", "application/json")
                .GET()
                .build();
        HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 200) {
            throw new IllegalStateException("Broker HTTP " + res.statusCode());
        }
        RelayInfo info = GSON.fromJson(res.body(), RelayInfo.class);
        if (info == null || info.host == null || info.host.isBlank() || info.port <= 0) {
            throw new IllegalStateException("Invalid relay response");
        }
        return info;
    }

    private static String safeMsg(Throwable t) {
        if (t == null) return "unknown";
        String m = t.getMessage();
        return (m != null && !m.isBlank()) ? m : t.getClass().getSimpleName();
    }

    private static final class RelayInfo {
        String id;
        String host;
        int port;
    }

    private static final class ForwardHandler extends ChannelInboundHandlerAdapter {
        private final Channel peer;

        ForwardHandler(Channel peer) {
            this.peer = peer;
        }

        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) {
            if (peer.isActive()) {
                peer.writeAndFlush(msg);
            } else if (msg instanceof ByteBuf bb) {
                bb.release();
                ctx.close();
            }
        }

        @Override
        public void channelInactive(ChannelHandlerContext ctx) {
            if (peer.isActive()) {
                peer.writeAndFlush(Unpooled.EMPTY_BUFFER).addListener(f -> peer.close());
            }
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            ctx.close();
            if (peer.isActive()) peer.close();
        }
    }

    private static final class ControlCodec extends ByteToMessageCodec<JsonObject> {
        @Override
        protected void encode(ChannelHandlerContext ctx, JsonObject msg, ByteBuf out) {
            byte[] json = GSON.toJson(msg).getBytes(StandardCharsets.UTF_8);
            int val = json.length;
            while ((val & 0xffffff80) != 0) {
                out.writeByte((val & 0x7F) | 0x80);
                val >>>= 7;
            }
            out.writeByte(val);
            out.writeBytes(json);
        }

        @Override
        protected void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) {
            in.markReaderIndex();
            int numRead = 0;
            int size = 0;
            byte read;
            do {
                if (!in.isReadable()) {
                    in.resetReaderIndex();
                    return;
                }
                read = in.readByte();
                size |= (read & 0x7F) << (7 * numRead);
                numRead++;
                if (numRead > 5) throw new IllegalStateException("VarInt too big");
            } while ((read & 0x80) != 0);

            if (in.readableBytes() < size) {
                in.resetReaderIndex();
                return;
            }
            byte[] buf = new byte[size];
            in.readBytes(buf);
            JsonObject obj = GSON.fromJson(new String(buf, StandardCharsets.UTF_8), JsonObject.class);
            if (obj != null) out.add(obj);
        }
    }
}
