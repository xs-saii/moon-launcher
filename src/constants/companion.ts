export const COMPANION_26_VERSIONS = [
  "26.1",
  "26.1.1",
  "26.1.2",
  "26.2",
  "26.3",
  "26.4",
] as const;

export function isCompanionSupportedVersion(version?: string | null): boolean {
  if (!version) return false;
  return (
    (COMPANION_26_VERSIONS as readonly string[]).includes(version) ||
    version.startsWith("1.21") ||
    version.startsWith("1.16")
  );
}

export function getRecommendedJavaVersion(version?: string | null): string {
  if (!version) return "21";
  if ((COMPANION_26_VERSIONS as readonly string[]).includes(version) || version.startsWith("26.")) {
    return "25";
  }
  if (version.startsWith("1.16") || version.startsWith("1.12")) return "8";
  if (
    version.startsWith("1.17") ||
    version.startsWith("1.18") ||
    version.startsWith("1.19") ||
    version === "1.20" ||
    version === "1.20.1" ||
    version === "1.20.2" ||
    version === "1.20.4"
  ) {
    return "17";
  }
  return "21";
}
