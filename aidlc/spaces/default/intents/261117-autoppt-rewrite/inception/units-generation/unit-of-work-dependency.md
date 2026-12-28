# Unit Dependencies: AutoPPT Rewrite

This file describes topology only: what can depend on what. It does not pick a build order or a critical path. Delivery Planning does that.

## Dependency Graph

A Unit depends on every Unit whose code, tests or recorded results it needs. Arrows read "depends on".

```mermaid
graph TD
  U1["U1 u1-spikes"]
  U2["U2 u2-first-slice"]
  U3["U3 u3-layout"]
  U4["U4 u4-service-builder"]
  U5["U5 u5-hymns-and-sharing"]
  U6["U6 u6-template-check"]
  U7["U7 u7-packaging"]
  U1 --> U2
  U3 --> U1
  U3 --> U2
  U4 --> U2
  U4 --> U3
  U5 --> U2
  U5 --> U4
  U6 --> U2
  U6 --> U3
  U6 --> U4
  U7 --> U2
  U7 --> U3
  U7 --> U5
```

The graph shows every edge of the edge block, ordering edges included (Changed 2026-12-28, u5-before-u7 reorder).

## Edge Block

```yaml
units:
  - name: u2-first-slice
    kind: ui
    depends_on: []
  - name: u1-spikes
    kind: spec
    depends_on: [u2-first-slice]
  - name: u3-layout
    kind: library
    depends_on: [u1-spikes, u2-first-slice]
  - name: u6-template-check
    kind: library
    depends_on: [u2-first-slice, u3-layout, u4-service-builder]
  - name: u4-service-builder
    kind: ui
    depends_on: [u2-first-slice, u3-layout]
  - name: u5-hymns-and-sharing
    kind: ui
    depends_on: [u2-first-slice, u4-service-builder]
  - name: u7-packaging
    kind: packaging
    depends_on: [u2-first-slice, u3-layout, u5-hymns-and-sharing]
```

The units in the edge block above are listed in the order Delivery Planning chose (U2, U1, U3, U6, U4, U5, U7). The engine does not build in listing order: with two Units that have no dependencies it took U1 first. So an ordering edge was added at the start of Construction (the developer's decision): `u1-spikes` depends on `u2-first-slice`. U2 is now the only Unit with no dependencies, so the engine builds it first. This edge is about build order, not code: U1 builds no code and needs nothing from U2. The spikes themselves still run by hand before Construction (Delivery Planning Q2), and U1 only records their results.

Two more ordering edges were added after U1 was approved (the developer's decision, 2026-12-08): `u6-template-check` and `u7-packaging` each also depend on `u3-layout`. With only U2 as their dependency the engine would take U6 or U7 before U3; the new edges make U3 the next Unit, as the Delivery Planning order (U3, U6, U4, U5, U7) intends. They are about build order only: U7 uses no code from U3 (Changed 2026-12-08, u3-layout reorder). U6's edge to U3 turned out to be a code edge: U6 uses U3's layouts and `TextMeasurer`, and also U4's Make slides settings check, so U6 depends on U2, U3 and U4, as unit-of-work.md says (Changed 2026-12-28, u5-before-u7 reorder; U6 was already approved, so this reorders nothing).

One more ordering edge was added after U6 was approved (the developer's choice "U5 first", 2026-12-28): `u7-packaging` also depends on `u5-hymns-and-sharing`. With U2 and U3 as its only dependencies the engine would take U7 before U5; the new edge makes U5 the next Unit, as the Delivery Planning order (U5 in B6 before U7 in B7) intends. It is an ordering edge only: U7 uses no code from U5 (Changed 2026-12-28, u5-before-u7 reorder).

## Why each edge exists

| Unit | Depends on | Reason |
|---|---|---|
| u1-spikes | u2-first-slice | An ordering edge, not a code edge. U1 builds no code and needs nothing from U2. It makes U2 the only root, so the engine builds the runnable slice first and the walking-skeleton ceremony runs on U2. The spikes run by hand before Construction, and U1 only records their results. |
| u2-first-slice | none | The runnable thin slice is the only root and the first runnable Unit. It does not wait for the spikes: S3 (sign-in) has a documented fallback, so U2 builds the primary sign-in and switches to the fallback if S3 fails. Delivery Planning may still schedule the spikes first. |
| u3-layout | u1-spikes, u2-first-slice | Needs the font and padding results of S1 (and the indent method of S2) from U1 for the paginator, and completes the thin `Paginator` and `PassageLayout` that U2 starts. |
| u4-service-builder | u2-first-slice, u3-layout | Completes the thin `MakeSlidesRun` of U2, adds screens to `ScreenViews`, and its Make slides run calls every layout of U3. |
| u5-hymns-and-sharing | u2-first-slice, u4-service-builder | Adds steps to `LibrarySync` (U2), adds the hymn editor to `SlideEditors` and the Reload button to Settings (U4), and `ReloadAllHymns` calls `ServiceBuilder` (U4). |
| u6-template-check | u2-first-slice, u3-layout, u4-service-builder | Uses the template reader, `Configuration`, `GoogleAuth`, `FileSecretStore` and the logging set-up from U2, the layouts and `TextMeasurer` from U3, and Make slides' settings check as U4 changed it (Changed 2026-12-28, u5-before-u7 reorder: it said U2 and an ordering edge to U3 only). |
| u7-packaging | u2-first-slice, u3-layout, u5-hymns-and-sharing | Adds the update screen to `ScreenViews` and wires `ReleaseChecker` into `Startup`, both in U2. The edges to U3 and U5 are ordering edges only, so U3 and then U5 are built first; U7 uses no code from either (Changed 2026-12-28, u5-before-u7 reorder). |

## Integration Points

- **Ports owned by `core`** (components.md, Ports): U2 defines the ports for Google, ESV, the library and the connectivity probe. Every later Unit adds implementations or users of these ports without changing their shape. A change to a port is a change to U2, so every Unit that depends on it must be rechecked.
- **`SlidePlan`**: produced by the layouts of U3 and read by `SlideWriter` of U2. U2 fixes its shape for one passage row, and U3 extends it for hymns and text. The shape is settled in Contract Design.
- **Shared data**: `secrets.json` and the settings file (U2, extended by U4), the service file (U4), and the library cache (U2, with the Reload swap in U5). Each has one writer: `SecretStore`, `UserSettings`, `ServiceStore` and `LibrarySync`.
- **Events**: `ConnectionMonitor` lost and restored events (U2) are used by `ScreenViews` in every Unit that adds a screen.

## Component edges that point to a later Unit

Some calls in `components.md` run from a component built in an earlier Unit to a component that a later Unit owns. None of them is a Unit edge, because each goes through a port owned by `core` or through a screen or editor that the later Unit adds itself. The earlier Unit builds and tests against a fake of the port.

| Call in components.md | Calling Unit | Owning Unit | How it is satisfied |
|---|---|---|---|
| `Startup` to `ReleaseChecker` | U2 | U7 | Through `ReleaseCheckerPort`. U2 runs start-up against a fake `ReleaseCheckerPort` that reports no newer version. U7 adds the real `ReleaseChecker` and the update screen. |
| `ScreenViews` to `ServiceBuilder`, `ErrorModel`, `MakeSlidesRun` | U2 | U4 | Not called in U2. U2 builds only the start-up screens and the wizard, which use `Startup`, `SetupService`, `GoogleAuth`, `UserSettings` and `ConnectionMonitor`. U4 adds the main window, the progress dialog and the error dialog to `ScreenViews`, and these calls appear then. |
| `ScreenViews` to `SlideEditors` | U2 | U4 | Same: U4 adds the editors and the screens that host them. |
| `ScreenViews` to `ReloadAllHymns` | U2 | U5 | U5 adds the Reload all hymns button and its confirmations to the Settings screen it extends, and the call appears then. |
| `SlideEditors` to `HymnStore` | U4 | U5 | U5 adds the hymn editor to `SlideEditors`, so the call exists only in U5's code. U4 builds the other editor kinds, which do not call `HymnStore`. |
| `MakeSlidesRun` (thin, in U2) to the layouts, `SlidesCleaner` and `ErrorModel` | U2 | U3, U4 | U2's thin run writes one passage row through its own thin `PassageLayout`. U4 completes the run and adds the calls to the full layouts (U3), `SlidesCleaner` and `ErrorModel`. |
| `ServiceBuilder` to `ReloadAllHymns` (clearing local edits) | U4 | U5 | The call is from `ReloadAllHymns` (U5) to `ServiceBuilder` (U4), which is a normal edge from U5 to U4. `ServiceBuilder` only offers the clearing step. |

## Parallel Development Opportunities

Units with no edge between them, and no chain of edges, may be built at the same time, each in its own copy of the project. The valid sets are:

- U2 is the only root, U1 follows U2, and U3 follows U1 and U2. U1 is a spec Unit with no app code.
- After U4, U5 and U6 have no edge between them and may be built at once. U7 follows U5.
- Only U3 needs U1's results, so S1 and S2 must be recorded before the paginator is built. U2, U6 and U7 do not need any spike result.

With the ordering edges the build order is U2, U1, U3, U4, then U5 and U6 in either order, then U7 (Changed 2026-12-28, u5-before-u7 reorder).

## First slice and the walking skeleton

U2 is the only root of the graph and is the first Unit that runs end to end, as Q3 chose. The team's walking skeleton is this slice (team.md). U1 is a `spec` Unit with no app code and cannot run, so it is not the slice. The owner first removed the edge from U2 to U1, and then added the ordering edge from U1 to U2 so that the engine starts with U2 (see the note under the edge block).

## Sources

- [Q2] to [Q8] units-generation-questions.md.
- [Q6] Only real code dependencies are drawn.

## Assumptions & Open Questions

- [assumption] U4 depends on U3 because its Make slides run plans every row type through the layouts. If Delivery Planning builds a U4 version that only makes passage slides first, that is a decision about order, not about the edge.
- [assumption] U7 depends only on U2 by code. The release is useful only after the other Units are done, which is an order decision for Delivery Planning, not an edge.
- [assumption] U2 does not depend on U1 for code. If S3 fails, U2's sign-in is changed to the documented fallback (the restricted `drive` scope is replaced by `drive.file` with the Google Picker), and that change belongs to U2. This is rework risk, accepted by the owner.

The graph has 7 Units and 13 edges, and no cycle (Changed 2026-12-28, u5-before-u7 reorder).
