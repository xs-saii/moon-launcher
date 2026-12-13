import React, { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { PlayerAnimation, SkinViewer, type PlayerObject } from "skinview3d";
import { DirectionalLight } from "three";

export interface HeroStageProps {
  active: boolean;
  username?: string;
  skinUrl?: string | null;
  uuid?: string;
  accountType?: "microsoft" | "offline";
  skinVariant?: "classic" | "slim" | null;
  isStanding: boolean;
  versionStr: string;
  loaderStr: string;
  instanceName: string;
  ramGb: string;
  modCount: number;
  isLaunching: boolean;
  isRunning: boolean;
  moonEnabled: boolean;
}

/* ------------------------------------------------------------------ */
/* Scene geometry (fractions of the GIF frame, 16:9)                    */
/* ------------------------------------------------------------------ */
const IMG_ASPECT = 16 / 9;
const SEAT = { x: 0.405, y: 0.655 };  // top seat of the oak log bench
const STAND = { x: 0.49, y: 0.87 };   // grass clearing beside the campfire
const MC_PX_FRAC = 0.0044;            // one Minecraft pixel when seated
const STAND_SCALE = 1.32;             // slightly closer/larger when standing in expanded scene

/* skinview3d PlayerObject has skin.position.y = +8, so model spans y = -16 (feet) .. +16 (head top), hips = -4.
   With lookY = 0 and CANVAS_UNITS = 40, the canvas spans y = -20 .. +20 (4 units margin top & bottom). */
const CANVAS_UNITS = 40;
const HEAD_TOP_FROM_TOP = 4; // (20 - 16)
const HIP_FROM_TOP = 24;     // (20 - (-4))
const FEET_FROM_TOP = 36;    // (20 - (-16))
const HEAD_X = 20;
const FOV = 15;

interface PoseState {
  targetStand: number;
  stand: number;
  mouseX: number;
  mouseY: number;
  mouseActive: boolean;
  speaking: boolean;
  speakAmt: number;
  headYaw: number;
  headPitch: number;
  light: DirectionalLight | null;
}

const clamp = (v: number, a: number, b: number) => Math.max(a, Math.min(b, v));
const smooth = (x: number) => x * x * (3 - 2 * x);

class StagePose extends PlayerAnimation {
  constructor(private s: PoseState) {
    super();
  }

  protected animate(player: PlayerObject, delta: number): void {
    const s = this.s;
    const t = this.progress;
    const dt = clamp(delta, 0.001, 0.05);

    s.stand += (s.targetStand - s.stand) * (1 - Math.exp(-dt * 5.5));
    if (Math.abs(s.targetStand - s.stand) < 0.0005) s.stand = s.targetStand;
    const sit = smooth(clamp(1 - s.stand, 0, 1));

    s.speakAmt += ((s.speaking ? 1 : 0) - s.speakAmt) * (1 - Math.exp(-dt * 8));

    const bodyYaw = 0.2 + 0.38 * sit + clamp(s.mouseX, -1, 1) * 0.12 * (s.mouseActive ? 1 : 0);
    const wantYaw = s.mouseActive
      ? clamp(s.mouseX, -1, 1) * 0.95 - bodyYaw * 0.55
      : Math.sin(t * 0.45) * 0.28 + 0.1;
    const wantPitch = s.mouseActive ? clamp(s.mouseY * 0.7, -0.45, 0.65) : Math.sin(t * 0.37) * 0.05;
    const k = 1 - Math.exp(-dt * 9);
    s.headYaw += (wantYaw - s.headYaw) * k;
    s.headPitch += (wantPitch - s.headPitch) * k;

    const sk = player.skin;
    player.rotation.y = bodyYaw;
    player.position.y = Math.sin(t * 1.9) * 0.1;

    // torso
    sk.body.rotation.x = 0.07 * sit + Math.sin(t * 1.9) * 0.012;

    // head: follows the cursor, nods while talking
    sk.head.rotation.y = s.headYaw + s.speakAmt * 0.07 * Math.sin(t * 3.3);
    sk.head.rotation.x = s.headPitch + s.speakAmt * 0.07 * Math.sin(t * 10.2);
    sk.head.rotation.z = -s.headYaw * 0.06;

    // legs: angled naturally over the front edge of the log bench when seated
    const tap = Math.sin(t * 2.3) * 0.045;
    sk.rightLeg.rotation.x = -sit * 1.15 + sit * tap + (1 - sit) * Math.sin(t * 0.9) * 0.02;
    sk.leftLeg.rotation.x = -sit * 1.15 - sit * tap - (1 - sit) * Math.sin(t * 0.9) * 0.02;
    sk.rightLeg.rotation.z = -0.05 * sit;
    sk.leftLeg.rotation.z = 0.05 * sit;

    // arms: hands resting on thighs/bench when seated, gesturing while talking
    const gest = 0.5 + 0.5 * Math.sin(t * 4.3);
    sk.leftArm.rotation.x = -0.52 * sit + Math.sin(t * 1.4) * 0.04;
    sk.leftArm.rotation.z = 0.06;
    sk.rightArm.rotation.x = -0.48 * sit + Math.sin(t * 1.4 + 1) * 0.04 - s.speakAmt * (0.35 + 0.75 * gest);
    sk.rightArm.rotation.z = -0.07 - s.speakAmt * 0.22 * Math.sin(t * 4.3);

    if (s.light) {
      s.light.intensity =
        2.1 + 0.55 * Math.sin(t * 7.3) * Math.cos(t * 3.1) + 0.25 * Math.sin(t * 13.0);
    }
  }
}

/* ------------------------------------------------------------------ */
/* Yapping                                                              */
/* ------------------------------------------------------------------ */
function pick<T>(arr: T[], avoid?: T): T {
  if (arr.length === 1) return arr[0];
  let v = arr[Math.floor(Math.random() * arr.length)];
  let guard = 0;
  while (v === avoid && guard++ < 6) v = arr[Math.floor(Math.random() * arr.length)];
  return v;
}

interface YapCtx {
  name: string;
  instanceName: string;
  version: string;
  loader: string;
  ramGb: string;
  modCount: number;
  moonEnabled: boolean;
  standing: boolean;
  accountType?: "microsoft" | "offline";
  hasSkin: boolean;
}

function greeting(name: string): string {
  const h = new Date().getHours();
  if (h < 5) return `Still up, ${name}? The fire's all yours.`;
  if (h < 12) return `Morning, ${name}! Coffee's a myth, fire's real.`;
  if (h < 18) return `Welcome back, ${name}! Good timing.`;
  return `Evening, ${name}. Perfect weather for blocks.`;
}

function buildPool(c: YapCtx): string[] {
  const p: string[] = [
    `Welcome back, ${c.name}!`,
    "Fire's crackling nicely tonight.",
    "I checked the treeline. No creepers. Probably.",
    "You can hit Launch whenever. I'll keep the fire warm.",
    "I can see your cursor, by the way. Not creepy at all.",
    "Fun fact: I've been sitting on this log since 1.0.",
    "This clearing has the best view in the whole biome.",
    "Stars are out. Zero lag. Love it.",
    `${c.instanceName} looks ready to go.`,
    `${c.loader} ${c.version}. Solid combo.`,
    `${c.ramGb} GB of RAM — ${parseFloat(c.ramGb) >= 6 ? "plenty of room to breathe." : "enough for vanilla, tight for shaders."}`,
  ];
  if (c.modCount > 0) {
    p.push(`${c.modCount} mods loaded in ${c.instanceName}. Hope none of them are creepers in disguise.`);
    p.push(`${c.modCount} mods installed. That's commitment.`);
  } else {
    p.push("Zero mods in here. A purist. I respect it.");
    p.push("Pop over to Mods if you want some performance boosters.");
  }
  p.push(
    c.moonEnabled
      ? "Moon Client's on, so you get the full HUD and menus."
      : "Moon Client's off for this one. Flip it on in Configure for the HUD."
  );
  if (c.version.startsWith("26")) p.push(`${c.version} is brand new. Still smells like fresh planks.`);
  else if (c.version.startsWith("1.21")) p.push(`${c.version} — Trial Chambers, good times.`);
  else if (c.version.startsWith("1.16")) p.push(`${c.version}. Classic Nether update.`);
  if (c.accountType === "microsoft") p.push("Signed in with Microsoft. Fancy.");
  if (c.accountType === "offline" && !c.hasSkin) p.push("Still on the default skin? Add yours in the account menu.");
  if (c.hasSkin) p.push("Sharp skin, by the way. I'd know.");
  if (c.standing) {
    p.push("Ahh, legroom. Much better.");
    p.push("Standing up changes the whole vibe, huh.");
    p.push("Big screen mode. I like it.");
  } else {
    p.push("This log is surprisingly comfortable.");
    p.push("Hide the instances panel and I'll stand up. Try it.");
  }
  return p;
}

const POKE_LINES = [
  "Hey! Personal space.",
  "Ow. Blocks have feelings too.",
  "Yes? Need something?",
  "Poke me again and I'm leaving with your diamonds.",
  "That tickles. Stop.",
  "I'm busy yapping, one sec.",
];

const LAUNCH_LINES = (c: YapCtx) => [
  `Booting ${c.instanceName}. Hold tight!`,
  "Checking Java, libraries, assets... the usual.",
  "Almost there. Don't blink.",
  "Downloading? Verifying? Whatever it is, I've got it covered.",
];

const RUNNING_LINES = [
  "Game's up! Go build something wild.",
  "I'll hold down the fort out here.",
  "Don't dig straight down. Please.",
];

/* ------------------------------------------------------------------ */
/* Component                                                            */
/* ------------------------------------------------------------------ */
export const HeroStage: React.FC<HeroStageProps> = (props) => {
  const {
    active,
    username,
    skinUrl,
    uuid,
    accountType,
    skinVariant,
    isStanding,
    versionStr,
    loaderStr,
    instanceName,
    ramGb,
    modCount,
    isLaunching,
    isRunning,
    moonEnabled,
  } = props;

  const hostRef = useRef<HTMLDivElement | null>(null);
  const charRef = useRef<HTMLDivElement | null>(null);
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const viewerRef = useRef<SkinViewer | null>(null);
  const poseRef = useRef<PoseState>({
    targetStand: isStanding ? 1 : 0,
    stand: isStanding ? 1 : 0,
    mouseX: 0,
    mouseY: 0,
    mouseActive: false,
    speaking: false,
    speakAmt: 0,
    headYaw: 0,
    headPitch: 0,
    light: null,
  });

  const [box, setBox] = useState({ w: 1000, h: 340 });
  const [bubble, setBubble] = useState<{ text: string; visible: boolean }>({ text: "", visible: false });

  const cleanName = username && username.trim() ? username : "Player";
  const hasSkin = Boolean(skinUrl);

  poseRef.current.targetStand = isStanding ? 1 : 0;

  /* ---- layout ---- */
  useEffect(() => {
    const el = hostRef.current;
    if (!el) return;
    const ro = new ResizeObserver((entries) => {
      const r = entries[0].contentRect;
      setBox({ w: Math.max(1, r.width), h: Math.max(1, r.height) });
    });
    ro.observe(el);
    return () => ro.disconnect();
  }, []);

  const layout = useMemo(() => {
    const { w: cw, h: ch } = box;
    const dw = Math.max(cw, ch * IMG_ASPECT);
    const dh = dw / IMG_ASPECT;
    const top = clamp(ch / 2 - 0.585 * dh, ch - dh, 0);
    const left = clamp(cw / 2 - 0.52 * dw, cw - dw, 0);

    const seatY = top + SEAT.y * dh;
    const standY = top + STAND.y * dh;
    const natural = dw * MC_PX_FRAC;
    const maxSeatU = (seatY - 38) / HIP_FROM_TOP;
    const seatU = clamp(Math.min(natural, maxSeatU), 3.2, 4.8);
    const maxStandU = (standY - 38) / FEET_FROM_TOP;
    const standU = clamp(Math.min(natural * STAND_SCALE, maxStandU), 4.0, 6.4);

    // Keep WebGL canvas at standing resolution so resizing never pops mid-transition
    const size = CANVAS_UNITS * standU;
    const seatScale = seatU / standU;
    const seat = {
      left: left + SEAT.x * dw - HEAD_X * standU,
      top: seatY - HIP_FROM_TOP * standU,
    };
    const stand = {
      left: left + STAND.x * dw - HEAD_X * standU,
      top: standY - FEET_FROM_TOP * standU,
    };
    return { dw, dh, left, top, u: standU, seatU, standU, seatScale, size, seat, stand };
  }, [box]);

  const layoutRef = useRef(layout);
  layoutRef.current = layout;

  // Sync DOM position & scale from the exact same `stand` progress as the 3D skeleton
  useEffect(() => {
    let raf = 0;
    const syncDom = () => {
      const el = charRef.current;
      const l = layoutRef.current;
      if (el) {
        const p = smooth(clamp(poseRef.current.stand, 0, 1));
        const curLeft = l.seat.left + (l.stand.left - l.seat.left) * p;
        const curTop = l.seat.top + (l.stand.top - l.seat.top) * p;
        const curScale = l.seatScale + (1 - l.seatScale) * p;
        el.style.left = `${curLeft}px`;
        el.style.top = `${curTop}px`;
        el.style.transform = `scale(${curScale})`;
        el.style.transformOrigin = isStanding ? "50% 90%" : "50% 60%";
      }
      raf = requestAnimationFrame(syncDom);
    };
    raf = requestAnimationFrame(syncDom);
    return () => cancelAnimationFrame(raf);
  }, [isStanding]);

  /* ---- 3D model ---- */
  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const viewer = new SkinViewer({
      canvas,
      width: 200,
      height: 200,
      pixelRatio: Math.min(window.devicePixelRatio || 1, 2),
    });
    viewerRef.current = viewer;

    viewer.controls.enableRotate = false;
    viewer.controls.enableZoom = false;
    viewer.controls.enablePan = false;
    viewer.controls.enabled = false;
    viewer.fov = FOV;

    // moonlit ambient + warm campfire key light from the right
    viewer.globalLight.color.set(0x8fa6dc);
    viewer.globalLight.intensity = 1.5;
    viewer.cameraLight.intensity = 0.22;
    const fire = new DirectionalLight(0xff9a4d, 2.1);
    fire.position.set(7, -3, 4);
    viewer.scene.add(fire);
    poseRef.current.light = fire;

    viewer.animation = new StagePose(poseRef.current);

    return () => {
      poseRef.current.light = null;
      viewerRef.current = null;
      viewer.dispose();
    };
  }, []);

  // keep camera framing in sync with the on-screen size of the model
  useEffect(() => {
    const v = viewerRef.current;
    if (!v) return;
    const px = Math.max(64, Math.round(layout.size));
    v.width = px;
    v.height = px;
    const lookY = 0;
    const dist = CANVAS_UNITS / 2 / Math.tan((FOV / 2) * (Math.PI / 180));
    v.controls.target.set(0, lookY, 0);
    v.camera.near = 0.1;
    v.camera.far = 1000;
    v.camera.position.set(0, lookY, dist);
    v.camera.lookAt(0, lookY, 0);
    v.camera.updateProjectionMatrix();
    v.controls.update();
  }, [layout.size]);

  useEffect(() => {
    const v = viewerRef.current;
    if (v) v.renderPaused = !active;
  }, [active]);

  // skin
  const skinSrc = useMemo(() => {
    if (skinUrl) return skinUrl;
    const offlineV3 = Boolean(uuid && uuid.length >= 15 && uuid[14] === "3");
    if (accountType === "microsoft" && uuid && !offlineV3) return `https://mc-heads.net/skin/${uuid}`;
    return skinVariant === "slim" ? "/alex.png" : "/steve.png";
  }, [skinUrl, uuid, accountType, skinVariant]);

  useEffect(() => {
    const v = viewerRef.current;
    if (!v) return;
    const model = skinVariant === "slim" ? "slim" : "default";
    let cancelled = false;
    v.loadSkin(skinSrc, { model }).catch(() => {
      if (!cancelled) v.loadSkin(model === "slim" ? "/alex.png" : "/steve.png", { model }).catch(() => {});
    });
    return () => {
      cancelled = true;
    };
  }, [skinSrc, skinVariant]);

  /* ---- cursor tracking ---- */
  useEffect(() => {
    const onMove = (e: MouseEvent) => {
      const el = charRef.current;
      if (!el) return;
      const r = el.getBoundingClientRect();
      const hx = r.left + r.width * (HEAD_X / CANVAS_UNITS);
      const hy = r.top + r.height * (6 / CANVAS_UNITS);
      const s = poseRef.current;
      s.mouseX = (e.clientX - hx) / 380;
      s.mouseY = (e.clientY - hy) / 260;
      s.mouseActive = true;
    };
    const onLeave = () => {
      poseRef.current.mouseActive = false;
    };
    window.addEventListener("mousemove", onMove, { passive: true });
    document.addEventListener("mouseleave", onLeave);
    return () => {
      window.removeEventListener("mousemove", onMove);
      document.removeEventListener("mouseleave", onLeave);
    };
  }, []);

  /* ---- yapping ---- */
  const ctxRef = useRef<YapCtx>({} as YapCtx);
  ctxRef.current = {
    name: cleanName,
    instanceName,
    version: versionStr,
    loader: loaderStr,
    ramGb,
    modCount,
    moonEnabled,
    standing: isStanding,
    accountType,
    hasSkin,
  };
  const priorityRef = useRef<string[]>([]);
  const skipRef = useRef<(() => void) | null>(null);

  const say = useCallback((line: string) => {
    priorityRef.current.push(line);
    skipRef.current?.();
  }, []);

  const lastStandingRef = useRef(isStanding);
  useEffect(() => {
    if (lastStandingRef.current !== isStanding) {
      lastStandingRef.current = isStanding;
      say(isStanding ? "Finally, I can stretch my legs!" : "Back on the log. Cozy.");
    }
  }, [isStanding, say]);

  useEffect(() => {
    if (isLaunching) say(pick(LAUNCH_LINES(ctxRef.current)));
  }, [isLaunching, say]);
  useEffect(() => {
    if (isRunning) say(pick(RUNNING_LINES));
  }, [isRunning, say]);
  const lastInstRef = useRef(instanceName);
  useEffect(() => {
    if (lastInstRef.current !== instanceName) {
      lastInstRef.current = instanceName;
      say(`Switching to ${instanceName}? Nice pick.`);
    }
  }, [instanceName, say]);

  useEffect(() => {
    let alive = true;
    let timers: number[] = [];
    let typing: number | undefined;
    let last = "";
    let first = true;

    const later = (fn: () => void, ms: number) => {
      const id = window.setTimeout(fn, ms);
      timers.push(id);
    };
    const clearAll = () => {
      timers.forEach(clearTimeout);
      timers = [];
      if (typing) clearInterval(typing);
      typing = undefined;
    };

    const speak = (text: string) => {
      if (!alive) return;
      last = text;
      let i = 0;
      poseRef.current.speaking = true;
      setBubble({ text: "", visible: true });
      typing = window.setInterval(() => {
        i += 1;
        setBubble({ text: text.slice(0, i), visible: true });
        if (i >= text.length) {
          clearInterval(typing);
          typing = undefined;
          poseRef.current.speaking = false;
          later(() => {
            setBubble((b) => ({ ...b, visible: false }));
            later(next, 1200 + Math.random() * 2600);
          }, 1800 + text.length * 38);
        }
      }, 30);
    };

    const next = () => {
      if (!alive) return;
      clearAll();
      let line = priorityRef.current.shift();
      if (!line) {
        if (first) {
          line = greeting(ctxRef.current.name);
        } else {
          line = pick(buildPool(ctxRef.current), last);
        }
      }
      first = false;
      speak(line);
    };

    skipRef.current = () => {
      clearAll();
      poseRef.current.speaking = false;
      later(next, 150);
    };

    later(next, 700);
    return () => {
      alive = false;
      skipRef.current = null;
      clearAll();
    };
  }, []);

  const onPoke = () => {
    say(pick(POKE_LINES));
  };

  const u = layout.u;

  return (
    <div ref={hostRef} className="absolute inset-0 overflow-hidden bg-[#0b0c10] select-none">
      {/* the real animated GIF, shown as-is */}
      <img
        src="/campfire_scene.gif"
        alt=""
        draggable={false}
        className="absolute max-w-none pointer-events-none"
        style={{ left: layout.left, top: layout.top, width: layout.dw, height: layout.dh, imageRendering: "auto" }}
      />

      {/* 3D player standing/sitting inside the scene (position/scale synced to poseRef.stand) */}
      <div
        ref={charRef}
        onClick={onPoke}
        className="absolute z-[5] cursor-pointer"
        style={{
          left: (isStanding ? layout.stand : layout.seat).left,
          top: (isStanding ? layout.stand : layout.seat).top,
          width: layout.size,
          height: layout.size,
          transform: `scale(${isStanding ? 1 : layout.seatScale})`,
          transformOrigin: isStanding ? "50% 90%" : "50% 60%",
        }}
      >
        {/* Ground / log contact shadow */}
        <div
          className="absolute left-1/2 -translate-x-1/2 rounded-full bg-black/55 blur-[3px] pointer-events-none transition-all duration-700"
          style={{
            width: u * (isStanding ? 12 : 14),
            height: u * 2.6,
            top: (isStanding ? FEET_FROM_TOP : HIP_FROM_TOP + 1.5) * u - u * 1.1,
          }}
        />
        <canvas ref={canvasRef} className="relative block w-full h-full" />

        {/* Minecraft-style nametag */}
        <div
          className="absolute left-1/2 -translate-x-1/2 px-2 py-0.5 text-[11px] font-semibold text-white bg-black/55 rounded-[3px] pointer-events-none whitespace-nowrap"
          style={{ top: Math.max(0, HEAD_TOP_FROM_TOP * u - 22) }}
        >
          {cleanName}
        </div>

        {/* speech bubble to the left of his head */}
        <div
          className="absolute pointer-events-none transition-opacity duration-200"
          style={{
            right: layout.size - (HEAD_X - 6.5) * u,
            top: Math.max(0, HEAD_TOP_FROM_TOP * u - 4),
            opacity: bubble.visible ? 1 : 0,
            width: Math.min(260, Math.max(180, HEAD_X * u + 40)),
          }}
        >
          <div className="relative ml-auto w-fit max-w-full px-3 py-2 rounded-xl bg-[#14161d]/95 border border-white/[0.13] text-[12.5px] leading-snug font-medium text-zinc-100 shadow-lg">
            {bubble.text || "\u00A0"}
            <span className="absolute -right-[5px] top-4 w-2.5 h-2.5 rotate-45 bg-[#14161d] border-t border-r border-white/[0.13]" />
          </div>
        </div>
      </div>
    </div>
  );
};
