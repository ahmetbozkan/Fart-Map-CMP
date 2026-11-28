/** The catalog seed's command line (STORY-01-06-01). Pure, so the prod opt-in is unit-tested. */
export interface SeedArgs {
  project?: string;
  /** `--confirm-prod`: the only way the catalog seed accepts the prod project. */
  confirmProd: boolean;
}

/** Parses `--project <id>` and `--confirm-prod` in any order. A flag is never taken as the project value. */
export function parseSeedArgs(argv: string[]): SeedArgs {
  const index = argv.indexOf("--project");
  const value = index >= 0 ? argv[index + 1] : undefined;
  return {
    project: value !== undefined && !value.startsWith("--") ? value : undefined,
    confirmProd: argv.includes("--confirm-prod"),
  };
}
