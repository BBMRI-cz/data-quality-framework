# Publishing Reports Publicly

A data quality report can be published as a citable, FAIR artefact: a stable public URL you can
reference from a paper, a repository record or a catalogue entry.

Publishing **freezes** the report's DQV export and its summary page at that moment and serves both
at a public URL that requires no login.

## What Gets Published

Publishing stores two frozen documents:

- the report's **DQV export as Turtle**, exactly what the authenticated export returns, plus a
  landing-page link and the publication date;
- the **HTML summary page** — the same page the PDF export is rendered from. It shows the report
  metadata, the results table (check, value, thresholds, status), the publication date and the
  SHA-256 checksum, and needs no JavaScript.

The export never contains query texts or patient-level data.

::: warning Publishing is irreversible
Once a report is published it cannot be unpublished, changed or deleted. The snapshot is also kept
if the agent that produced the report is later removed, so the public URL keeps working forever.
:::

## How to Publish

Only **administrators** can publish. On the report's detail page in the server UI, click
**Publish publicly** and confirm the dialog. The page then shows a **Public** badge; use
**Copy public link** to copy the public URL.

The public URL has the form:

```
https://<your-server>/api/v1/published-reports/<report-id>
```

Publication metadata (date, publisher, URL and SHA-256 checksum) is also available to logged-in
users at `GET /api/v1/reports/<report-id>/publication`.

## Content Negotiation

The public URL answers with the format the client asks for:

| `Accept` header | Response |
|---|---|
| `text/html` | The frozen HTML summary page |
| `text/turtle`, `*/*` or no header | The stored Turtle, byte for byte |
| `application/ld+json` | JSON-LD, converted from the stored Turtle |

```bash
curl -H 'Accept: text/html'          https://<your-server>/api/v1/published-reports/<report-id>
curl -H 'Accept: text/turtle'        https://<your-server>/api/v1/published-reports/<report-id>
curl -H 'Accept: application/ld+json' https://<your-server>/api/v1/published-reports/<report-id>
```

Clients that cannot set headers can use the `format` query parameter instead, which overrides
`Accept`: `?format=html`, `?format=ttl` or `?format=jsonld`. Unsupported types return `406`;
unknown or unpublished report IDs return `404`.

## Verifying Integrity

The publication page and the publication metadata include the SHA-256 checksum of the stored
Turtle. Because `text/turtle` responses are byte-identical to the stored document, anyone can
verify it:

```bash
curl -s -H 'Accept: text/turtle' https://<your-server>/api/v1/published-reports/<report-id> | sha256sum
```

The printed digest must match the published `sha256`. This lets readers confirm the content has
not changed since publication.

## Caching

Published responses never change, so they are cached aggressively: each response carries
`Cache-Control: public, max-age=31536000, immutable`, an `ETag` derived from the checksum
(a matching `If-None-Match` returns `304` Not Modified), and `Vary: Accept` plus
`Link: rel="alternate"` headers pointing at the other formats.

## See Also

- [Server Configuration](./configuration.md)
- [Manifests](./manifests.md)
