# Privacy Configuration

The agent adds random noise to every number it reports. [Privacy & Security](./privacy.md) explains how this protects
patients and where its limits are. You set the strength of the protection on the **Differential Privacy** page of the
agent UI, or with environment variables (see [Configuration](./configuration.md)).

## Settings

| Setting          | What it does                                                                  | Default   | Allowed            |
|:-----------------|:------------------------------------------------------------------------------|:----------|:-------------------|
| `epsilon`        | Privacy budget (ε) of one report. Lower means more noise and stronger protection. | `3.0`     | `0.1` – `10`       |
| `minThreshold`   | Noisy counts below this value are reported as 0.                              | `50`      | `≥ 10`             |
| `noiseRefreshPeriodDays` | Days after which a published value gets a scheduled fresh noise draw. | `90`      | `1` – `3650`       |
| `noiseMechanism` | Type of noise, `LAPLACE` or `GAUSSIAN`. Keep `LAPLACE` unless you have a specific reason. | `LAPLACE` |                    |
| `delta`          | Only used by `GAUSSIAN`: the small probability that the guarantee does not hold. | `1e-8`    | `> 0` and `≤ 1e-5` |

The agent rejects out-of-range values. If an environment override is invalid, the agent logs an error and applies
none of the overrides, so the stored settings stay in effect.

## Choosing epsilon

ε is shared by everything in one report. 80 % goes to the quality checks, split equally between them, and 20 % to the
patient and sample totals. The more checks you run, the more noise each one gets.

Average difference between the published and the real count, with the default 17 checks:

| ε             | Each check    | Patient total | Sample total   |
|:--------------|:--------------|:--------------|:---------------|
| 1             | ± 21 patients | ± 10          | ± 200 samples  |
| 3 (default)   | ± 7 patients  | ± 3           | ± 67 samples   |
| 10            | ± 2 patients  | ± 1           | ± 20 samples   |

How much this matters depends on the size of the site. At 10 000 patients, ± 7 disappears when the result is rounded
to whole percent. At 300 patients it is about two percentage points.

The default of 3 is a moderate guarantee rather than a strong one. It was chosen so that results stay useful for sites
with a few thousand patients. Lower values protect better but make small sites' results mostly noise. Values above
about 5 give little formal protection, although single patients are still hard to spot in practice.

## Per-check budgets

You can give an individual check its own share of ε (the *epsilon budget* of the check), for example to make an
important check more accurate. The other checks share what is left. If the per-check budgets take up the whole check
share, the agent ignores them and splits the share equally.

## Noise mechanism

Laplace noise suits single counts and gives the plain ε guarantee. Gaussian noise is common in other systems, but here
it adds about six times more noise for the same ε and weakens the guarantee by δ for every fresh value it draws: a
report with 17 fresh Gaussian draws has a total δ of at most 17 × δ. Reused values keep the δ of their original draw
and add no further δ when resent; changing δ affects only future draws. A single value never gets more than ε = 1 with
Gaussian noise; if a check's share is larger (few checks or a large per-check budget), the agent uses 1, which adds
more noise. The patient and sample totals always use Laplace noise.

## Repeated reports

The agent resends each published value unchanged, so stable data costs no further privacy and cannot be averaged
out. A value gets fresh noise only when:

- an administrator refreshes it (see below), or
- `noiseRefreshPeriodDays` days (default 90) have passed since its last draw — the scheduled baseline.

New checks get their first draw immediately. Every fresh draw is recorded in the noise ledger and spends ε, and the
central server cannot trigger a refresh. See
[Limits you should know about](./privacy.md#limits-you-should-know-about).

## Local-only reports {#local-only-reports}

If you want to look at a report before anything leaves the site, turn off **Send this report to central servers**
in the **Generate Report** dialog, or turn off automatic reporting on the **Differential Privacy** page (see
[Connecting to a Central Server](./configuration.md#connecting-to-a-central-server)). Local-only reports are still
noised, but they spend no privacy budget: fresh draws are not recorded in the noise ledger and pending refreshes
wait for the next shared report. The budget figures therefore count shared reports only. The reports list marks
each report as **SHARED**, **LOCAL ONLY** or **NOT DELIVERED**.

## Refresh published values after fixing data

After you fix the data behind your checks (for example a mapping or deduplication problem), the published values
still show the old noisy draws. When you click **Generate Report**, a dialog shows the privacy budget consumed in
the last 365 days, the additional budget this report will spend and the list of values. All values are ticked,
i.e. refreshed; untick values you did not change to resend their last published value and save budget. New checks
and values past the scheduled refresh period are always refreshed. The dialog also has a **Send this report to
central servers** switch (on by default; with no active central server the dialog is skipped and the report is
generated locally). With it on, the dialog shows
which central servers receive the report; with it off the value list is hidden and the report costs ε 0 — pending
refreshes apply to the next shared report (see [Local-only reports](#local-only-reports)).

Refreshing spends ε, so refresh after data fixes or on the scheduled baseline — not casually.