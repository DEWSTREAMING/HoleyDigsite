# Archived asset scripts

These are the one-off scripts that drew the textures and models of each phase when it was built. They are kept for
reference only (how a texture was drawn, which palette a block uses) and must not be rerun.

Why: most of the files they once wrote have since been changed by hand or now belong to another generator. Running an
old script over them brings the old look back. That is how the Outback Crate lost its new textures once.

- Every script here stops at its first line (`import _archived`). Do not remove that line.
- They are not listed in `tools/generators.json`, so no file belongs to them. `python tools/owners.py <file>` names the
  generator that owns a file today, or says it is hand-made.
- Several no longer run anyway: they read textures that were removed later, or import live tools that stayed in `tools/`.
- Need something one of them made? Copy the part you need into a live generator (or a new `tools/make_<thing>.py`),
  declare its outputs in `tools/generators.json` and run `python tools/check_data.py`.

Checked on 2026-11-10 in a throwaway copy of the project: 4 of the 28 crash and 13 more would change shipped files.
The rest still gave the same files that day, but nothing keeps it that way.
