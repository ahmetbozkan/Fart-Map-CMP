import { randomInt } from "node:crypto";

/**
 * Friend codes (add-friend decision 5, ADR-0036): `LOUD-TACO-7K4Q`, two words from their own reviewed lists plus a
 * 4-character tail. Pure: no I/O, no logging. Codes already handed out keep their words, so a word that ever leaves
 * these lists must stay readable for [parseFriendCode].
 */

/** Approved by the owner on 2026-12-29. Never shares a word with the display-name lists (displayNames.ts). */
export const FIRST_WORDS: readonly string[] = [
  "LOUD", "BOLD", "BRAVE", "CALM", "CHILL", "CLEVER", "COZY", "CRISPY", "CRUMBY", "DAPPER", "DIZZY", "DROWSY",
  "EAGER", "EPIC", "FANCY", "FLUFFY", "FROSTY", "FUNKY", "FUZZY", "GENTLE", "GIANT", "GIDDY", "GLAD", "GLOSSY",
  "GOLDEN", "GRAND", "GROOVY", "GRUMPY", "HANDY", "HAPPY", "HASTY", "HUNGRY", "ICY", "ITCHY", "JAZZY", "JUMBO",
  "JUMPY", "KIND", "LAZY", "LEAKY", "LOFTY", "LUCKY", "LUNAR", "MAGIC", "MELLOW", "MERRY", "MESSY", "MINTY",
  "MISTY", "MODEST", "MOODY", "NEAT", "NIFTY", "NIMBLE", "NOISY", "NUTTY", "ODD", "PEPPY", "PERKY", "PICKY",
  "PLUCKY", "PROUD", "PUFFY", "PUZZLED", "QUICK", "QUIET", "QUIRKY", "REGAL", "ROWDY", "ROYAL", "RUSTY", "SALTY",
  "SHINY", "SHY", "SILLY", "SLEEPY", "SLOW", "SMUG", "SNAPPY", "SNAZZY", "SOGGY", "SOLAR", "SPICY", "SPOOKY",
  "STINKY", "STURDY", "SUNNY", "SWIFT", "TANGY", "TINY", "TOASTY", "VAGUE", "WACKY", "WARM", "WILD", "WISE",
  "WITTY", "WOBBLY", "WONKY", "ZIPPY",
];

export const SECOND_WORDS: readonly string[] = [
  "TACO", "ANCHOR", "BADGER", "BAGEL", "BANJO", "BARREL", "BASKET", "BEACON", "BISCUIT", "BLENDER", "BONGO",
  "BUCKET", "BURRITO", "BUTTON", "CACTUS", "CAMEL", "CANDLE", "CANOE", "CARROT", "CASTLE", "CHEESE", "CHILI",
  "COOKIE", "CRAYON", "CUPCAKE", "DONUT", "DRAGON", "DRUM", "ENGINE", "FALCON", "FERRET", "FIDDLE", "FLUTE",
  "GADGET", "GARLIC", "GECKO", "GIRAFFE", "GOBLIN", "GONG", "GOOSE", "GRAVY", "GUITAR", "HAMMOCK", "HELMET",
  "HIPPO", "IGLOO", "JACKET", "KAZOO", "KETTLE", "KOALA", "LADDER", "LANTERN", "LEMON", "LLAMA", "LOBSTER",
  "MAGNET", "MANGO", "MITTEN", "MOOSE", "MUFFIN", "MUSTARD", "NACHO", "NOODLE", "NUGGET", "OCTOPUS", "ONION",
  "OTTER", "OYSTER", "PANCAKE", "PANDA", "PARROT", "PENGUIN", "PEPPER", "PICKLE", "PILLOW", "PIRATE", "PIZZA",
  "POTATO", "PRETZEL", "PUDDLE", "PUFFIN", "RACCOON", "RADISH", "ROBOT", "SADDLE", "SAUCER", "SOCK", "SOFA",
  "SPOON", "TEAPOT", "TOASTER", "TROMBONE", "TURNIP", "TURTLE", "WAFFLE", "WAGON", "WALRUS", "WOMBAT", "YETI",
  "ZEBRA",
];

/** No vowels (so few accidental words) and none of 0 O, 1 I L, 2's lookalike Z, 5 S, 6 or 8. */
export const TAIL_ALPHABET = "BCDFGHJKMNPQRTVWX23479";
export const TAIL_LENGTH = 4;

/** Longest text a lookup accepts: room for the whole shared message with its store links. */
export const MAX_CODE_INPUT = 500;

// Digits and V can be read as letters ("R4P3"), so a tail is checked in that reading; the list is spelled with U for V.
const READS_AS: Record<string, string> = { "3": "E", "4": "A", "7": "T", "9": "G", "V": "U" };
const NASTY = [
  "FCK", "FUCK", "FUK", "FUX", "FKN", "FKD", "CUNT", "CNT", "KNT", "KUNT", "CUM", "DCK", "PRN", "RAPE", "RPE", "TWAT",
  "TWT", "WANK", "WNK", "KKK", "KKE", "NGR", "NGG", "NGA", "NEG", "FAG", "FGT", "FGG", "TARD", "RTRD", "BTCH", "BCH",
  "GUK", "TRAN", "PAK", "PED", "MAP", "CP", "XXX", "NUDE", "PUTA",
  "JAP", "CHNK", "JEW", "UAG",
];

/** True when a tail could be read as a slur, a sexual word or the like; such a tail is never handed out. */
export function isNastyTail(tail: string): boolean {
  const read = [...tail].map((char) => READS_AS[char] ?? char).join("");
  return NASTY.some((word) => read.includes(word));
}

/** A new code in its stored form. `random(min, maxExclusive)` is crypto by default, injectable for tests. */
export function generateFriendCode(random: (min: number, maxExclusive: number) => number = randomInt): string {
  const pick = (from: ArrayLike<string>): string => from[random(0, from.length)];
  let tail: string;
  do {
    tail = Array.from({ length: TAIL_LENGTH }, () => pick(TAIL_ALPHABET)).join("");
  } while (isNastyTail(tail));
  return `${pick(FIRST_WORDS)}-${pick(SECOND_WORDS)}-${tail}`;
}

const CODE = new RegExp(`(${FIRST_WORDS.join("|")})(${SECOND_WORDS.join("|")})([${TAIL_ALPHABET}]{${TAIL_LENGTH}})`);

/**
 * The stored form of the first friend code in [text], or null. Case, spaces, dashes and other punctuation don't
 * matter (nor does the dot a Turkish keyboard puts on a capital I), and the code may sit inside the whole shared message.
 */
export function parseFriendCode(text: string): string | null {
  const match = CODE.exec(text.normalize("NFKD").toUpperCase().replace(/[^A-Z0-9]/g, ""));
  return match ? `${match[1]}-${match[2]}-${match[3]}` : null;
}
