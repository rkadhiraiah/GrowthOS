# ADR-0004: S3-Compatible Object Storage — MinIO EOL & Permissive Alternatives

- **Status:** Proposed (Decision required before Sprint 2 media storage task)
- **Date:** 2026-12-27

## Context
The project baseline initially suggested MinIO for local/self-hosted S3-compatible object storage. Research conducted in December 2026 verified that **MinIO Community Edition reached End-of-Life (EOL)**: the open-source `minio/minio` repository was archived as read-only under AGPLv3 and official community binary/container releases ceased in favor of commercial MinIO AIStor. Relying on archived unpatched images introduces security and CVE risk.

## Decision
1. **Abstract all file/media access behind an `ObjectStoragePort`** using standard AWS S3 SDK v2 protocol (Apache-2.0), avoiding vendor-specific APIs.
2. **Do not deploy archived MinIO community builds in staging or production.**
3. Evaluate two actively maintained **Apache-2.0** open-source S3-compatible replacements for local/self-hosted deployments:
   - **RustFS** (Apache-2.0, lightweight single-binary MinIO-compatible drop-in; younger codebase — validate maturity before prod).
   - **SeaweedFS** (Apache-2.0, mature small-file S3 storage; slightly more components to run).
   *(Alternative: Garage is lightweight, though AGPLv3; managed cloud S3/R2 remains an option in production where budget allows.)*

## Consequences
- **Positive:** Eliminates unpatched EOL container risk and AGPLv3 copyleft exposure in SaaS distribution; retains 100% S3 API portability.
- **Open Action:** Benchmark **RustFS** vs **SeaweedFS** in Docker Compose during Sprint 1–2 before locking the default image.
