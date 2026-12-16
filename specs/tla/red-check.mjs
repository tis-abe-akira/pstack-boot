#!/usr/bin/env node
// Red check for TodoSafe (formalize-spec step 6.2).
// For each invariant or property, apply one edit that breaks the place keeping it true to a copy of
// TodoSafe.tla, model-check the copy with only that invariant or property, and expect TLC to report it.
// The committed model is never touched. Run ./run-tlc.sh --setup-only first.
// Usage: node specs/tla/red-check.mjs
import { execFileSync, spawnSync } from "node:child_process";
import { mkdtempSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const here = dirname(fileURLToPath(import.meta.url));
const jar = join(here, ".cache", "tla2tools-v1.8.0.jar");
// Edit the PlusCal source only: drop the generated translation, pcal.trans writes it again.
const model = readFileSync(join(here, "TodoSafe.tla"), "utf8").replace(
  /\\\* BEGIN TRANSLATION[\s\S]*\\\* END TRANSLATION/,
  "\\* BEGIN TRANSLATION\n\\* END TRANSLATION",
);
const constants = readFileSync(join(here, "TodoSafe.cfg"), "utf8").split("INVARIANTS")[0];

// One case per invariant or property: { target, property?, edit, from, to }.
const cases = [
  {
    target: "NoLostUpdate",
    edit: "Write: the compare-and-set no longer compares the version",
    from: "CasMatches(r, q) == r.exists /\\ r.version = q.expected",
    to: "CasMatches(r, q) == r.exists",
  },
  {
    target: "VersionCountsAcceptedWrites",
    edit: "Apply: a title change does not raise the version",
    from: 'q.kind = "title"  -> [r EXCEPT !.title = q.title, !.version = r.version + 1]',
    to: 'q.kind = "title"  -> [r EXCEPT !.title = q.title]',
  },
  {
    target: "DeletedIsFinal",
    edit: "Write: the compare-and-set no longer requires that the row exists",
    from: "CasMatches(r, q) == r.exists /\\ r.version = q.expected",
    to: "CasMatches(r, q) == r.version = q.expected",
  },
  {
    target: "RejectedChangesNothing",
    edit: "Write: a failed compare-and-set still stores the computed row",
    from: 'outcome := "conflict";',
    to: 'outcome := "conflict";\n                row := nxt;',
  },
  {
    target: "RejectionIsGenuine",
    edit: "Decide: never accepts (always conflict)",
    from: 'ELSE "accept"',
    to: 'ELSE "conflict"',
  },
  {
    target: "NoTitleChangeWhenDone",
    edit: "Decide: a title change on a done row is accepted",
    from: 'ELSE IF q.kind = "title" /\\ r.status = "DONE" THEN "locked"\n        ELSE "accept"',
    to: 'ELSE "accept"',
  },
  {
    target: "Termination",
    property: true,
    edit: "no fairness: a client may stop forever",
    from: "(*--fair algorithm TodoSafe",
    to: "(*--algorithm TodoSafe",
  },
];

let failures = 0;
for (const c of cases) {
  if (model.split(c.from).length !== 2) {
    console.error(`${c.target}: edit anchor must occur exactly once in TodoSafe.tla: ${c.from}`);
    process.exit(2);
  }
  const dir = mkdtempSync(join(tmpdir(), "todo-redcheck-"));
  try {
    const tla = join(dir, "TodoSafe.tla");
    const cfg = join(dir, "TodoSafe.cfg");
    writeFileSync(tla, model.replace(c.from, c.to));
    writeFileSync(cfg, `${constants}${c.property ? "PROPERTIES" : "INVARIANTS"}\n    ${c.target}\n`);
    execFileSync("java", ["-cp", jar, "pcal.trans", "-nocfg", tla], { stdio: "ignore" });
    const run = spawnSync(
      "java",
      ["-XX:+UseParallelGC", "-cp", jar, "tlc2.TLC", "-deadlock", "-noGenerateSpecTE", "-workers", "auto",
        "-metadir", join(dir, "states"), "-config", cfg, tla],
      { encoding: "utf8" },
    );
    const out = run.stdout + run.stderr;
    const expectedCode = c.property ? 13 : 12;
    const reported = c.property
      ? out.includes(`Temporal property ${c.target} was violated`)
      : out.includes(`Invariant ${c.target} is violated`);
    const states = out.match(/^([\d,]+) states generated, ([\d,]+) distinct states found/m);
    const ok = run.status === expectedCode && reported;
    if (!ok) failures++;
    console.log(
      [
        ok ? "RED (ok)  " : "GREEN (!!)",
        c.target.padEnd(28),
        `exit ${run.status}`,
        states ? `${states[1]} generated / ${states[2]} distinct` : "",
        `| ${c.edit}`,
      ].join("  "),
    );
  } finally {
    rmSync(dir, { recursive: true, force: true });
  }
}

if (failures > 0) {
  console.error(`${failures} invariant(s) stayed green after their breaking edit: strengthen them.`);
  process.exit(1);
}
