export function parseDurationToMs(value: string, fallbackMs: number): number {
  const match = /^(\d+)\s*([smhd])$/i.exec(value.trim());
  if (!match) return fallbackMs;
  const amount = Number.parseInt(match[1], 10);
  const unit = match[2].toLowerCase();
  const multiplier = unit === 's' ? 1000 : unit === 'm' ? 60_000 : unit === 'h' ? 3_600_000 : 86_400_000;
  return amount * multiplier;
}

export function parseDurationToSeconds(value: string, fallbackSeconds: number): number {
  return Math.floor(parseDurationToMs(value, fallbackSeconds * 1000) / 1000);
}

export function addDuration(date: Date, value: string, fallbackMs: number): Date {
  return new Date(date.getTime() + parseDurationToMs(value, fallbackMs));
}
