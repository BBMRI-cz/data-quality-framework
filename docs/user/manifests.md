# Manifests

A manifest is a curated set of quality checks published by a central Data Quality Server. Instead of creating
quality checks by hand, you can download a manifest version from a registered server and install all of its checks
in one step. Every manifest version is cryptographically signed by the server, and your agent verifies that
signature before anything is installed.

## Before You Start

1. **Register the server** — add the central server under **Servers** (see
   [Deployment](./deployment.md) for the full setup).
2. **Add the server's public key** — open the server's detail page and paste its public key into the **Public Key**
   section (**Add Key**). The agent uses this key to verify manifests; without it, downloads are refused. See
   [Trusted Central Servers](#trusted-central-servers) below for where to get the key.

## Browsing Manifests

1. Open **Servers** and pick the server.
2. Click **Manifests** to see everything the server has published, including how many versions each manifest has and
   when the latest one was published.
3. Click a manifest to open its detail page.

Nothing is stored on your agent while browsing — lists and details are fetched live from the server.

## Inspecting a Manifest Version

The detail page always opens on the **latest version**. Use the **Version** picker to switch to any previously
published version. For the selected version you can see:

- **Version details** — when it was published, the ID of the signing key, and its signature. Click
  **View Signed Body** to inspect the exact signed payload.
- **Quality checks** — the checks pinned by this version, with their category, type, and thresholds. Click any check
  to open its full details, including the complete query.

## Downloading a Version

Click **Download v\<n\>** on the manifest detail page. Before anything is installed, the agent shows you what will
change:

1. The agent verifies the version's signature against the public key you configured.
2. A review window lists every check that would be **added**, **changed** or **removed** compared with what is
   installed from this manifest now, with the full queries. For a changed check you see the installed query and
   the new one side by side. Changed settings, such as thresholds or the privacy budget, are listed with the
   installed and the new value.
3. Checks whose query deserves a closer look are marked with a warning, for example a query that compares a patient
   identifier with a fixed value. Warnings do not block the install; you decide.
4. Click **Install v\<n\>** to install exactly the checks you reviewed. Nothing is installed or run before that.

The installed checks appear in **Quality Checks** and are picked up by your report runs like any locally created
check. Every install is recorded in the **Audit Log** with your user name and the version.

Downloading again — the same version or a newer one — **replaces the previous installation** of that manifest
instead of adding duplicates. If the selected version is already installed and nothing changed, the agent tells you
so and installs nothing.

The server publishes manifests, but it cannot install anything on your agent: only what you approve here runs on
your data.

### When a Download Is Refused

The agent refuses to install a version (and stores nothing) when:

- **No public key is configured** for the server — add it on the server's detail page and try again.
- **The signature is missing or invalid** — the version may be unsigned or was altered in transit. Contact your
  server operator.
- **A check type is not supported by the agent** — the manifest contains a check the agent cannot execute (for
  example, a legacy check). The error message names the affected checks; ask your server operator to publish a
  version without them.
- **The version changed after you reviewed it** — the server now returns different checks for this version than
  the ones you saw. Click **Download v\<n\>** again and review the new changes.

## Trusted Central Servers

This section lists public keys of central servers operated by trusted partners. Copy the key of your server into the
**Public Key** section of its detail page as described above.

If your server is not listed yet, ask your server operator for the key — every server also exposes it directly at
`GET /api/v1/public-key`.

**Central Data Quality Server** (https://quality-dashboard.bbmri-eric.eu/) — operated by BBMRI-ERIC

```text
-----BEGIN PUBLIC KEY-----
MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAESJFJVtYIiEeuLde0IUHS1hdZjvSI
JRW1R7+W2Zu0gHjmX/B3Rd20o6696PYBMh7WQi2rEfDEn7tchd9GyDr+og==
-----END PUBLIC KEY-----
```

## See Also

- [Publishing Manifests on the Server](./server/manifests.md)
- [Data Quality Agent Configuration](./configuration.md)
