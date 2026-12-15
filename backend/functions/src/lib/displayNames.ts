import { randomInt } from "node:crypto";

/**
 * The server copy of the app's `DisplayNameGenerator` (shared/.../core/domain/profile/Profile.kt): "<Adjective> <Noun>
 * <10–99>" from the same curated lists (a parity test reads the Kotlin file). Used when a banned name is swapped out
 * (edit-profile decision 7). Every result is 3–24 characters, so it passes the rename rule.
 */
export const ADJECTIVES: readonly string[] = [
  "Sneaky", "Mighty", "Silent", "Breezy", "Rumbling", "Noble", "Cosmic", "Fizzy", "Gusty", "Humble",
  "Jolly", "Legendary", "Mysterious", "Polite", "Rapid", "Sassy", "Thunderous", "Turbo", "Whispering",
  "Zesty", "Bubbly", "Dramatic", "Fearless", "Majestic",
];

export const NOUNS: readonly string[] = [
  "Bean", "Breeze", "Cloud", "Trumpet", "Tornado", "Whistle", "Bubble", "Captain", "Comet", "Duke",
  "Gust", "Hurricane", "Legend", "Maestro", "Ninja", "Rocket", "Squeaker", "Storm", "Tuba", "Wizard",
  "Zephyr", "Baron", "Balloon", "Thunder",
];

/** `random(min, maxExclusive)`; crypto by default, injectable for tests. */
export function generateDisplayName(random: (min: number, max: number) => number = randomInt): string {
  const adjective = ADJECTIVES[random(0, ADJECTIVES.length)];
  const noun = NOUNS[random(0, NOUNS.length)];
  return `${adjective} ${noun} ${random(10, 100)}`;
}
