export interface PerformanceEngineMod {
  id: string;
  name: string;
  author: string;
  description: string;
  license: string;
  url: string;
  matchingKeys: string[];
}

export const FLUX_PERFORMANCE_MODS: PerformanceEngineMod[] = [
  {
    id: "sodium",
    name: "Sodium",
    author: "JellySquid / CaffeineMC",
    description: "Next-generation modern OpenGL rendering engine & chunk meshing pipeline.",
    license: "LGPL-3.0",
    url: "https://github.com/CaffeineMC/sodium-fabric",
    matchingKeys: ["sodium"],
  },
  {
    id: "lithium",
    name: "Lithium",
    author: "JellySquid, 2No2Name, CaffeineMC",
    description: "General-purpose physics, mob AI, collision & chunk loading optimization.",
    license: "LGPL-3.0",
    url: "https://github.com/CaffeineMC/lithium-fabric",
    matchingKeys: ["lithium"],
  },
  {
    id: "ferritecore",
    name: "FerriteCore",
    author: "malte0811",
    description: "Aggressive memory usage reductions for blockstates, models & textures.",
    license: "MIT",
    url: "https://github.com/malte0811/FerriteCore",
    matchingKeys: ["ferritecore", "ferrite-core"],
  },
  {
    id: "immediatelyfast",
    name: "ImmediatelyFast",
    author: "RaphiMC",
    description: "Immediate-mode HUD, GUI, entity & text rendering buffer batching.",
    license: "LGPL-3.0",
    url: "https://github.com/RaphiMC/ImmediatelyFast",
    matchingKeys: ["immediatelyfast", "immediately-fast"],
  },
  {
    id: "modernfix",
    name: "ModernFix",
    author: "embeddedt",
    description: "All-in-one dynamic resource loading, launch speedup & memory leak fixes.",
    license: "LGPL-3.0",
    url: "https://github.com/embeddedt/ModernFix",
    matchingKeys: ["modernfix"],
  },
  {
    id: "krypton",
    name: "Krypton",
    author: "Tuxed (astei)",
    description: "Optimized client-server networking stack & Netty packet pipeline.",
    license: "LGPL-3.0",
    url: "https://github.com/astei/krypton",
    matchingKeys: ["krypton"],
  },
  {
    id: "starlight",
    name: "Starlight",
    author: "Spottedleaf",
    description: "Sub-chunk light engine rewrite for pre-1.20 Minecraft versions.",
    license: "LGPL-3.0",
    url: "https://github.com/Spottedleaf/Starlight",
    matchingKeys: ["starlight"],
  },
  {
    id: "cloth-config",
    name: "Cloth Config v2",
    author: "shedaniel",
    description: "Core configuration and mod dependency framework.",
    license: "LGPL-3.0",
    url: "https://github.com/shedaniel/cloth-config",
    matchingKeys: ["cloth-config", "cloth_config"],
  },
  {
    id: "moreculling",
    name: "More Culling",
    author: "FX - PR0CESS",
    description: "Extends Sodium culling to blockstates, leaves, beacon beams and items.",
    license: "MIT",
    url: "https://github.com/FxMorin/MoreCulling",
    matchingKeys: ["moreculling"],
  },
  {
    id: "entityculling",
    name: "Entity Culling",
    author: "Tr7zw",
    description: "Async raytracing entity and tile-entity occlusion culling.",
    license: "MIT",
    url: "https://github.com/tr7zw/EntityCulling",
    matchingKeys: ["entityculling"],
  },
  {
    id: "nvidium",
    name: "Nvidium",
    author: "caffeinemc",
    description: "NVIDIA mesh shader hardware acceleration pipeline.",
    license: "LGPL-3.0",
    url: "https://github.com/CaffeineMC/nvidium",
    matchingKeys: ["nvidium"],
  },
];

export function isPerformanceEngineMod(filename: string, displayName?: string): boolean {
  const lowerFile = filename.toLowerCase();
  const lowerName = displayName ? displayName.toLowerCase() : "";
  return FLUX_PERFORMANCE_MODS.some((mod) =>
    mod.matchingKeys.some((k) => lowerFile.includes(k) || lowerName.includes(k))
  );
}
