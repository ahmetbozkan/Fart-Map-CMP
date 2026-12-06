# graph.json format and build script

`docs/breakdown/graph.json` is the single source of truth for epics and edges. Waves, unlocks, the critical path and folder numbering are computed by the script, never written by hand.

The JSON keeps the script's original field names: `areas` holds the epic **kinds**, and `chunks` holds the **epics**.

```json
{
  "project": {
    "name": "Fart Map",
    "summary": "From 0.0.1 to launch ready."
  },
  "areas": [
    { "id": "foundation", "name": "Foundation" },
    { "id": "journey",    "name": "Journey" },
    { "id": "assets",     "name": "Assets" },
    { "id": "owner",      "name": "Owner" }
  ],
  "chunks": [
    {
      "id": "design-system",
      "title": "Design system",
      "area": "foundation",
      "size": "M",
      "summary": "Visual direction picked from HTML variants, then tokens, type, components and the mockup kit in Compose and HTML.",
      "doneWhen": "Every journey can build screens from the Compose components and mock up with the HTML kit.",
      "dependsOn": []
    }
  ]
}
```

Fields:
- `areas[].color` is optional; the viewer assigns a color per kind in listed order.
- `chunks[].id`: short kebab-case (`design-system`, `log-fart`, `assets-avatars`, `owner-store-products`).
- `size`: `S` (1–2 chunks), `M` (3–5), `L` (6–8).
- `summary`: 1–3 sentences, shown in the viewer's side panel.
- `doneWhen`: one sentence, shown in the side panel.
- `dependsOn`: ids of hard dependencies only.

## Script

```
python3 <skill-dir>/scripts/build_graph.py docs/breakdown/graph.json [--check] [--out PATH]
```

- Validates: unique ids, known kinds, known dependency ids, valid sizes, no cycles. Errors exit non-zero.
- Warns: redundant transitive edges, epics that neither depend on nor unlock anything, waves with a single L bottleneck.
- Computes: wave per epic (1 + max wave of its dependencies), unlocks, critical path weighted by size (S=1, M=2, L=3), and the `NN-<id>` folder order (by wave, then kind order, then id).
- Without `--check`, writes `graph.html` next to `graph.json` (or to `--out`) from `assets/graph-viewer.html`. Each epic's file is shown as `epics/NN-<id>/epic.md`.
