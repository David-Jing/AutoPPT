# Rules: u1-spikes

The rules for recording the spikes (FR17.1; US17.1). They apply to this Unit's record and to the Units that read it.

```yaml
rules:
  - id: BR1.1
    statement: Every spike has a recorded result of pass, fail or deferred, with its evidence.
    category: policy
    applies_to: SpikeResult
    trigger: The spike is run, or its run is moved to another Unit.
    logic: IF a spike has been run THEN record pass or fail and where the evidence is; IF its run is moved THEN record deferred.
    violation: U1 is not complete.
    source: FR17.1, AC17.1.1

  - id: BR1.2
    statement: A failed spike uses its documented fallback, and the result names it.
    category: policy
    applies_to: SpikeResult
    trigger: A spike fails.
    logic: IF status is fail THEN fallbackUsed is true and the fallback from feasibility-assessment.md (S1 a Google Fonts family measured with its own files; S2 none since 2026-12-12, a fail is recorded and the developer decides (Changed 2026-12-12, u3-layout functional-design); S3 the drive.file scope with the Google Picker) is recorded, and the Unit it changes (U2 or U3) is named.
    violation: The result is incomplete and the Unit it changes cannot plan its work.
    source: FR17.1, AC17.1.2

  - id: BR1.3
    statement: A deferred spike names the Unit that runs it, and that Unit records the result.
    category: constraint
    applies_to: SpikeResult
    trigger: A spike is moved out of U1.
    logic: IF status is deferred THEN deferredTo names the Unit, and that Unit's design runs the spike before it builds what depends on it.
    violation: The risk the spike tests is left untested.
    source: FR17.1

  - id: BR1.4
    statement: The values a spike sets live in the AutoPPTData configuration files, not in this record.
    category: constraint
    applies_to: SpikeValue
    trigger: A spike sets a value.
    logic: IF a spike sets a layout or font value THEN it is committed to layout.yaml or fonts.yaml in AutoPPTData, and this record names the commit.
    violation: The app reads a different value from the one recorded.
    source: FR17.1, FR5.7

  - id: BR1.5
    statement: A result that covers only part of a spike's question says so, and the later Units cover the rest.
    category: policy
    applies_to: SpikeResult
    trigger: A spike is run on less than its full sample.
    logic: IF the result covers only some slide types THEN scope names them, and each later Unit that builds another slide type checks its slides against the same values and adjusts them if needed.
    violation: A later slide type overflows its box with values tuned only for another type.
    source: FR17.1, FR5.7
```

## Rules summary

| Rule | What it says |
|---|---|
| BR1.1 | Every spike has a recorded result (pass, fail or deferred) and its evidence. |
| BR1.2 | A failed spike uses its documented fallback, named in the result. |
| BR1.3 | A deferred spike names the Unit that runs it. |
| BR1.4 | Spike values live in AutoPPTData's `layout.yaml` and `fonts.yaml`; the record names the commit. |
| BR1.5 | A partial result names what it covers; later Units check the rest. |
