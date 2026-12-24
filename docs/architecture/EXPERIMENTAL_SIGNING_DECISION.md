# Experimental signing continuity — P2.4-A decision proposal

Status: **PROPOSED; OWNER SELECTION REQUIRED**. This document does not authorize a
new key, application identity, device installation, migration or production release.
Engineering branch: `p1/codex-camera-runtime`. Current observations originate from
the P2.3 supervised session, not a new P2.4 physical inspection.

## Existing identities and risks

| Identity | Known installed certificate SHA-256 | Continuity boundary |
| --- | --- | --- |
| `com.precisioncam.app` | `80cbe446281e9e20c9b84c7881125994eefd49346888a08e8094940e65132d04` | Protected normal application; never targeted by the Lab preflight/install procedure |
| `com.precisioncam.app.lab` | `0fc0c53de3af1804e94cb36d3fc242e6ed1d82cb11fc0a7e18f531c7237325c2` | Old code5 Lab; five journal files with contents/recovery UNKNOWN. Preserve application and private data |
| `com.precisioncam.neurallab` | same `0fc0c53d…` above | Old code1 CPU controls; current CI candidate code2 has another certificate and is blocked |
| `com.precisioncam.app.lab.p23` | same `80cbe446…` local certificate above | Owner-approved coexistence package, installed code8. Local signing continuity is useful only while the matching private key remains available and approved |
| `com.precisioncam.denoiselab` | `35e527ba0d5b10e97665692d38b3dc39890b9dc14b8a403e41a3dd2e85606ffd` | Installed code1 original CI APK. A future ephemeral CI debug key is not assumed compatible |

The certificate is public verification material; the private signing key is not in
the APK or recoverable from its fingerprint. A higher versionCode cannot repair a
signing mismatch. Package renaming creates a separate sandbox, not an upgrade or a
safe implicit migration of the old journal/photographs. Uninstalling an old package
can destroy its app-private originals and is never the resolution proposed here.

## Proposed owner decisions

1. **Near-term Camera tests:** retain the existing `.lab.p23` identity and its known
   local certificate for a future explicitly approved update, if the owner confirms
   that the corresponding existing key can be protected and backed up. Allocate a
   new versionCode greater than8 and a P2.4 preview version before installation.
   Do not copy/print the key or its password into logs, source, artifacts or reports.
   This is a development certificate, not production signing qualification.
2. **Sustainable internal distribution:** owner supplies/authorizes a dedicated
   persistent internal-testing certificate and chooses its application identity.
   If it cannot sign the current package compatibly, use an explicitly approved
   absent coexistence identity. The existing unsigned `internalTesting` build is
   not a replacement for the installed normal app; its current applicationId is
   the normal identity and must not be installed as a Lab shortcut.
3. **CPU Control Lab:** use an approved backup matching `0fc0c53d…` if one exists,
   or prepare an owner-selected separate identity and exact preflight. Neither
   option was selected or executed during P2.4-A. Old CPU data stays untouched.
4. **Denoiser:** the installed CI certificate also needs continuity. Preserve this
   application while deciding whether an approved matching key or a separate
   future package will be used. Do not overwrite it with a random new CI build.

No credential was created, rotated, exported or committed by this assignment.
Production signing and any Android signing-lineage/rotation design require their
own owner approval and API compatibility review.

## CI and reproducibility

Current debug CI builds use ephemeral runner-generated certificates. Their APK
hash, certificate, source SHA, version and ABI are recorded per artifact. A green
workflow does not establish in-place update compatibility. Private source/artifact
gates remain active; no GitHub Release, Pages deployment or public upload occurs.

After an owner decision, a controlled job could sign an unsigned approved variant
using an owner-provided key stored as a protected environment secret, with manual
environment approval. Keep temporary key material outside the checkout, disable
command echo for secret handling, avoid passwords in arguments/logs, remove only
the job-owned temporary key, and verify the resulting APK with apksigner. Such a
job is **NOT IMPLEMENTED/ENABLED** here. Do not place a key in the APK artifact.

Version allocation should be per package, strictly increasing for changed
installable builds, and recorded in an owner-controlled ledger. The exact source
SHA and SHA-256 distinguish artifacts even while engineering builds retain code8
for compile/CI verification. Same versionCode or certificate alone is insufficient
to identify a tested executable. No newly compiled P2.4 APK was installed.

## Required installation preflight

Use the existing read-only `tools/apk_install_preflight.py`, an explicit authorized
device serial and exact expected Lab identity. Authenticate the candidate artifact;
verify package, minSdk/ABI, versionCode, SHA-256 and certificate. Inspect installed
executable identity and fixed-directory counts without opening old private media.
UNKNOWN retention blocks an existing update; certificate mismatch stays BLOCKED.
The helper's current version comparison must not be described as enforcing the
proposed stricter monotonic release-allocation policy; allocation is a separate
owner-controlled prerequisite.

A passing preflight is not installation authorization. Present the exact candidate,
certificate match, retained-data status and proposed action, then obtain explicit
owner approval before installing. Recheck immediately before installation. Never
uninstall, clear data, downgrade, bypass signing, replace the normal app, or consume
the real retained Infinix MP4 as a fixture.

Migration/export of retained originals must be separately approved and verified;
there is no automatic cross-package migration. Preserve the old sandbox until the
owner has independently verified any approved recovery/export. Public downloads
and production credentials remain outside this decision.
