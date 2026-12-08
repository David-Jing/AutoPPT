# Entities: u1-spikes

Unit U1 (kind `spec`) records the result of the three spikes and the values they set (unit-of-work.md U1; FR17.1; US17.1). It has no app code and owns no component in `inception/domain-design/components.md`, so these entities describe the record itself, not a data store. The requirement it serves is FR17.1 in `inception/requirements-analysis/requirements.md`, and the values it records feed FR5.7 there (the paginator's measurement). The values a spike sets are kept where the app reads them: the AutoPPTData configuration files.

```yaml
entities:
  - name: Spike
    description: One experiment run before the build to test a risky guess (high-level-design.md §12).
    attributes:
      - name: id
        type: string
        required: true
        unique: true
        allowed_values: [S1, S2, S3]
      - name: question
        type: text
        required: true
        description: What the spike answers.
      - name: passCondition
        type: text
        required: true
        description: What counts as a pass, from high-level-design.md §12.
      - name: documentedFallback
        type: text
        required: true
        description: What is used instead if the spike fails (feasibility-assessment.md, Spikes to Run First).
    relationships:
      - to: SpikeResult
        cardinality: one-to-one
        direction: Spike has one SpikeResult

  - name: SpikeResult
    description: The recorded outcome of one spike.
    attributes:
      - name: spike
        type: reference
        references: Spike.id
        required: true
        unique: true
      - name: status
        type: enum
        required: true
        allowed_values: [pass, fail, deferred]
      - name: scope
        type: text
        required: false
        description: What the result covers when it covers less than the whole question (for example, passage slides only).
      - name: fallbackUsed
        type: boolean
        required: true
        default: false
        constraints: true only when status is fail.
      - name: deferredTo
        type: reference
        references: Unit
        required: false
        constraints: Required when status is deferred; empty otherwise.
      - name: evidence
        type: text
        required: true
        description: Where the result is recorded (a checklist line, a commit, the person's answer).
      - name: recordedOn
        type: date
        required: true
    relationships:
      - to: SpikeValue
        cardinality: one-to-many
        direction: SpikeResult sets zero or more SpikeValues

  - name: SpikeValue
    description: One setting a spike fixed, kept in the AutoPPTData configuration and read by U2 and U3.
    attributes:
      - name: file
        type: enum
        required: true
        allowed_values: [layout.yaml, fonts.yaml]
      - name: key
        type: string
        required: true
      - name: value
        type: text
        required: true
      - name: unit
        type: string
        required: false
        description: For example pt, or a multiple of the font size.
    constraints:
      - The value in the AutoPPTData file is the source of truth; this record names the commit that set it.
```

## Summary

A **Spike** is one of the three experiments (S1 text measurement, S2 the hanging indent with a superscript verse number, S3 Google sign-in as an unverified app), with its pass condition and its documented fallback. Each has one **SpikeResult**: pass, fail or deferred, with what it covers, whether the fallback is used, the Unit it moved to when deferred, and where the evidence is. A result can set **SpikeValues**: the layout and font settings in the AutoPPTData configuration files that the app reads.
