# DeerFlow frontend patches

The ordered patch chain for the pinned frontend import is recorded in
`../manifest.json`, including each patch's affected files, reason, and SHA-256.

- `0001-memory-bff-use-server-gateway.patch` changes only the two server-side
  memory Route Handlers to use the existing server-only gateway configuration,
  then adds a regression test. It prevents the upstream `127.0.0.1:8001`
  fallback from bypassing the selected Haifa target. It does not change UI,
  branding, client state, or response payloads.

The original import is pinned to
`bytedance/deer-flow@e545c28ac301e6f9feae247c513d8ea8f83df294`. The verifier reconstructs the pinned frontend,
applies all recorded patches, and compares the resulting inventory when a
source checkout is supplied.

Patch `0012-haifa-product-branding.patch` adds the approved Haifa Agent Super
Harness product presentation, centralized brand constants and product links,
localized About content, and narrow-screen header wrapping. Protocol and
persisted identifiers remain unchanged; upstream docs, demos, and license
attribution remain identifiable. See `../SOURCE.md` for scope and validation.

If a future approved change is unavoidable, store a reproducible patch here,
set `import.modified` to `true`, change `import.patchStatus`, and document the
reason, affected protocol surface, tests, and resulting inventory digest in
`../manifest.json` and `../SOURCE.md`.
