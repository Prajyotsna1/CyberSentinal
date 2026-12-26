# M7 · Production review

**27 December 2026 · Hold for both consumer packages.** The [production decision](PRD_V5.md#8-production-approval-and-rollback) belongs to the release owner. This tool prepares compact, arm64 **direct APK** reviews for Standard offline and Connected with optional incoming screening. It records the unsigned bundles for engineering review. A store, another channel, a different model set or another package needs its own review.

| Build 44 candidate | Release JVM tests | Release lint | Engineering record | Draft decision |
| --- | ---: | --- | --- | --- |
| Standard · `com.example.scamcallmonitor` | 150 passed | Clean | [Build and hashes](evidence/m7-integrity-standard/build.json) | [Hold](evidence/m7-integrity-standard/review.json) |
| Connected · `com.example.scamcallmonitor.connected` | 167 passed | Clean | [Build and hashes](evidence/m7-integrity-connected/build.json) | [Hold](evidence/m7-integrity-connected/review.json) |

Both versions are development previews. No production APK has been signed, no approvals have been issued and no controlled rollout has started. English, Hindi, Marathi and Hinglish remain on Hold for each RAM tier. Standard has no phone role. Connected adds optional local number rules, with no internet permission. Accounts, the replacement dialler, live warnings and automatic ending are excluded. Lab, Phone, Pilot and the account sandbox cannot pass this review. Emulator results and the [shadow rehearsal](M6_BUILD48.md) remain development evidence.

The [Android 16 emulator checks](M7_EMULATOR_CHECKS.md) passed 84 Standard, 88 Connected and 89 Lab instrumentation tests. Temporary test-signed copies of these two release payloads exercised offline Help in four languages. Connected also passed all 50 simulated incoming decisions and allowed all three fixtures after role withdrawal and regrant. These checks leave D1, D2 and D6 physical qualification open.

## Source recovery and release identity

Commit `998504f` stored 13,496 NUL bytes in `app/build.gradle.kts`. Commit `619427a` restored the script and 22 other damaged Android release inputs from the verified M7 working snapshot. A fresh local clone built Standard and Connected release APKs and passed 150 Standard release, 167 Connected release and 164 Lab debug JVM tests. The remaining local edits were kept separate.

The [source verifier](../scripts/release-source.py) found 28 damaged files in `998504f` and five remaining in `e0ee534`. Commit `2125837` restored the original PRD PDF, setup guide, backend Firestore rules and both backend test files from intact local copies. A fresh clone preserved all five files. All 15 PDF pages rendered, and the backend passed three contract tests and five local Firebase emulator tests. The account sandbox remains outside the Android release scope.

The table covers a clean clone of `7986551`. All 2,549 tracked files passed the source scan. Both unsigned APKs and AABs matched the earlier clean [Standard](evidence/m7-git-standard/build.json) and [Connected](evidence/m7-git-connected/build.json) builds of `108fe92` byte for byte. The release scripts changed, so the input manifests differ. The only differences in the dependency reports were Gradle timings.

The earlier working-tree [Standard build](evidence/m7-standard/build.json) and [Connected build](evidence/m7-connected/build.json) included an uncommitted Android 15 emulator workaround in `IndicReader` and one extra shared regression test. Those runs passed 151 and 168 tests respectively. Keep their [Standard](evidence/m7-standard/review.json) and [Connected](evidence/m7-connected/review.json) decisions separate. The clean build does not include that workaround. Rebuild and requalify after integrating any additional changes.

## Reproduce the engineering checks

Use Python 3.11+, Git, OpenSSH with `ssh-keygen -Y`, JDK 21, the cached Gradle dependencies, SDK 36, Build Tools 36.0.0, CMake 3.22.1 and NDK 28.2.13676358. Set `ANDROID_HOME` and `JAVA_HOME`. Add the NDK's `toolchains/llvm/prebuilt/<host>/bin` directory, Build Tools and command-line tools to PATH. Leave the optional Gradle properties for device calls, account tests, bundled Indic packs and independent datasets unset.

Run from a clean checkout containing the recorded commit, with fresh output directories. The paths shown below hold the recorded candidates on the original host. Use a different parent directory there for another run. The [preparation script](../scripts/prepare-release.py) refuses to replace an earlier review. The two `check-release` commands below each return **1** for the current drafts.

```sh
python3 scripts/release-source.py
python3 scripts/release-source.py --staged
python3 scripts/test-release.py
python3 scripts/test-evaluation.py
python3 scripts/prepare-release.py --require-clean standard out/m7/integrity/standard
python3 scripts/prepare-release.py --require-clean connected out/m7/integrity/connected
python3 scripts/check-release.py out/m7/integrity/standard
python3 scripts/check-release.py out/m7/integrity/connected
```

The first two read-only checks scan every tracked Git blob in HEAD and the proposed index respectively. Use `--revision <ref>` to inspect a particular commit. The scan rejects zero-filled files, empty or NUL-damaged source text and missing PDF headers or trailers. It reports affected paths and returns 2 on failure. Run `--staged` before committing. No hook is installed.

Preparation scans the full commit before Gradle runs. Only Android release inputs enter the snapshot. The verifier compares their paths, contents and executable flags against Git, including staged and untracked inputs. A good working file cannot hide a zero-filled committed input. A development snapshot with changed inputs always stays on Hold. With `--require-clean`, any difference stops preparation before assembly. The checker scans the full recorded commit again before accepting a Go.

Each private review contains `source.tar.gz`, `inputs.sha256`, dependency information, an unsigned APK and an unsigned AAB. The checker verifies their digests against `build.json`. For a clean candidate it also compares the input list and every regular archive member to the named commit without extracting the archive. Use a trusted checkout with that Git history available. Missing history or an altered snapshot fails verification. Keep the full review private. Only the aggregate records above belong in Git.

- The script builds in a fresh temporary copy, offline with the Gradle build cache disabled. It runs the release variant's assembly, bundle, JVM and lint tasks. Common tests run separately in each variant. The counts overlap. No physical tests or independent cohorts run here.
- The [package audit](../scripts/check-packages.py) covers both candidate APKs and AABs. The earlier working-tree run also checked Lab and all five debug APKs. It checks the dependency graph, manifests, DEX, permissions, exports, assets, native libraries and APK ZIP alignment. Standard also runs [B02](../scripts/check-standard.sh). Both compact packages include the same 16 source assets. All eight native libraries match their respective bundle copies and have at least 16 KB ELF LOAD alignment. These checks do not exercise hardware with 16 KB pages.
- All 30 [synthetic review tests](../scripts/test-release.py) and 22 evaluation tests passed. The review tests cover source corruption, altered archives, device coverage, screening thresholds, failed rollback steps, incident reports, external stops and signed stage progression.

The [APK integration test](../scripts/test-release-apk.py) runs separately from the synthetic tests. Run it from the checkout containing this guide with the full private preview directories available. It uses `keytool` and `apksigner` to sign temporary copies with disposable test keys. For each build the verifier checked the certificate, ZIP payload, manifest, package contents and alignment, then rejected a deliberately incorrect certificate pin. The test discards the keys and signed copies. It leaves the unsigned candidates and their decisions unchanged.

```sh
python3 scripts/test-release-apk.py out/m7/integrity/standard out/m7/integrity/connected
```

### Rebuild from the local archive

The first two Standard builds differed in `libcs_media.so`. The compiler had embedded the temporary checkout directory in diagnostic strings. The [release compiler options](../app/src/main/cpp/media/CMakeLists.txt) now use relative source paths. Preparation rejects libraries containing the absolute build root. The snapshot omits `.git`, so the vendored native build warns that its Git metadata is unavailable. Use the external revision and input manifest for provenance.

On 27 December, all 2,327 clean input checksums matched the Git revision and the extracted archive. A fresh build from the archive ran 123 Gradle tasks with the build cache disabled. Both unsigned APKs and both AABs matched their respective reviewed artifacts byte for byte. This verifies a repeat on this host with the same toolchain. Keep the exact release signatures and artifacts for any subsequent approval.

Use the archived sources and cached toolchain to repeat the comparison on the same host. First verify the archive and input list against the engineering record. The following commands assume both candidates were made from the same inputs. They leave the temporary build directory available for inspection.

```sh
set -e
review="$PWD/out/m7/integrity"
cmp "$review/standard/inputs.sha256" "$review/connected/inputs.sha256"
work=$(mktemp -d)
tar -xzf "$review/standard/source.tar.gz" -C "$work"
(
  cd "$work"
  shasum -a 256 -c "$review/standard/inputs.sha256"
  ./gradlew --offline --no-build-cache --max-workers=2 \
    :app:assembleStandardRelease :app:bundleStandardRelease \
    :app:assembleConnectedRelease :app:bundleConnectedRelease
  for track in standard connected; do
    cmp "$review/$track/unsigned.apk" "app/build/outputs/apk/$track/release/app-$track-release-unsigned.apk"
    cmp "$review/$track/unsigned.aab" "app/build/outputs/bundle/${track}Release/app-$track-release.aab"
  done
)
```

## Complete a review

Keep the full review in restricted storage. Never include recordings, conversations, phone numbers, account information, private signing material or device identifiers in any evidence file. Use neutral fixture labels and aggregate reports.

1. Freeze an eligible release version. Use the approved signing process to produce `release.apk` from the audited `unsigned.apk`. Use APK signing blocks with unchanged ZIP entries. Put the final SHA-256 and the signer's certificate SHA-256 in `review.json` as `release_apk_sha256` and `signer_sha256`. Obtain the trusted pin independently. Recheck target SDK, licences and channel requirements at submission.
2. Fill the generated `evidence/devices.csv` header with one aggregate row per physical configuration and language. Use the **signed APK digest**. Use `physical`, a vendor and non-identifying model and firmware labels, numeric API, `4GB`, `6-8GB` or `above-8GB`, then `en`, `hi`, `mr` or `hi-Latn`. Use 0 or 1 for the Indian dual-SIM and current stable flags. D1 and D6 must each say `pass`. QA verifies which API is current. The checker requires all 12 language and tier combinations, at least three vendors, APIs 31, 33, 34, 35, 36 and current stable, and an Indian dual-SIM device.
3. Connected also requires a carrier label, at least 50 eligible incoming calls per configuration, zero incorrect rejections, zero missed deadlines, integer p95 under 500 ms and `pass` for D2. Record withheld numbers, missing callbacks, contacts, simulated failures and role changes separately. Use only approved test numbers. Never place emergency or public helpline calls during testing.
4. Add each remaining written report as `evidence/<gate>.md`. Identify the exact package, signed digest and configurations covered. Include outcomes, limitations, references to controlled supporting evidence and unresolved defects. The tool verifies file integrity and structured device results. The reviewers must verify the substance of the reports and the independence of the trials.

| Gate names | Required review |
| --- | --- |
| `M0`, `licences`, `signing` | Source, rebuild, dependencies, model provenance, corresponding source obligations, signing identity and upgrade path |
| `M2-core`, `M2-media`, `M2-speed`, `M2-usability` | [Independent Core and usability results](CORE_EVALUATION.md), [media results](MEDIA_EVALUATION.md), exact pack hashes, critical meaning, speed and per-tier [thresholds](PRD_V5.md#proposed-release-thresholds) |
| `D1`, `D6`, `accessibility`, `two-speaker-review`, `help-destinations` | [Physical exercise details](PRD_V5.md#6-physical-device-acceptance-plan), expected and observed outcomes, privacy and failure cases, two fluent reviewers per language, Indian Help checks |
| `M1`, `D2`, `screening-policy` | Connected only. Screening behaviour, measured callback coverage, timing, exclusions, policy and distribution review |
| `privacy-legal`, `channel`, `closed-testing`, `rollback` | Data and network review, consent, retention, permissions, disclosures, distribution authorization, closed trial and witnessed rollback rehearsal |

### Rollback rehearsal

On controlled devices, rehearse halting distribution and installing a corrected, upgrade-compatible build. Check that basic calling and Help remain available. For Connected, also rehearse disabling screening. Record the procedure, observations, failures and independent witness in `evidence/rollback.md`.

Copy `templates/rollback.json` to `evidence/rollback.json`. Keep the package unchanged. Set `apk_sha256` to the signed candidate digest and `report_sha256` to the SHA-256 of the exact Markdown bytes. Use lowercase hexadecimal throughout. Set `date` to the rehearsal date in YYYY-MM-DD format, no later than the decision. Set `owner` to the review's `rollback_owner` and give the witness a distinct label. Record a boolean outcome for every check. Any failed check holds the release. Reviewers must verify the underlying exercise.

Run `python3 scripts/check-release.py <folder> --show-hashes` to print the current `evidence_sha256` mapping for review. This read-only mode returns 1. The `rollback` entry hashes the completed JSON, which in turn binds the written report. Copy the checked mapping into the record. Record the decision date, rollback owner, open defects and stop events. The choices are `Go`, `Hold` and `Excluded`. Every shipping combination must have its own Go. These builds expose every listed language and tier, so a partial approval holds the package. Remove unqualified capabilities and rebuild before requesting a narrower review.

### Independent signatures

Each reviewer signs the identical final bytes of `review.json` using a distinct approved key. The release environment supplies a protected trust directory outside the review. Never take trust settings from the candidate. Three files are required for a Go.

| File | Maintainer and contents |
| --- | --- |
| `apk-cert.sha256` | Release engineering supplies the independently verified certificate digest. |
| `allowed_signers` | The OpenSSH file maps `engineering`, `independent-qa`, `privacy-legal` and `release-owner` to authorized public keys. |
| `stopped-apks.json` | Operations maintains a JSON object mapping signed or unsigned APK digests to an incident name below or `operator_hold`. Use `{}` only when there are no active stops. A missing, malformed or symlinked stop list blocks approval. |

After approval the independent QA reviewer runs the following in the review directory.

```sh
role=independent-qa
ssh-keygen -Y sign -f "$REVIEWER_KEY" -n "cybersentinel-m7-$role" < review.json > "$role.sig"
```

Run `python3 scripts/check-release.py <folder> --trust <trusted-directory>` from a trusted checkout. Exit 0 verifies a signed Go for that digest and stage. Exit 1 withholds rollout. Exit 2 indicates invalid or unverifiable inputs. Any nonzero result blocks rollout. The [checker](../scripts/check-release.py) neither signs the release nor deploys it.

## Monitor, expand or stop

Begin at 1%. After each approved stage, including 100%, write `evidence/stage-N.md` and complete a copy of `templates/stage-N.json` in `evidence/`. Replace N with the percentage. Record the exact package, signed APK digest, report digest and `stage_percent`. Set `approval_sha256` to the hash of the exact `review.json` that authorized **that stage**. Date the observation on or after its approval and no later than today or the next decision.

Record a positive integer for `observed_installations` and nonnegative integer counts for `unintended_disconnect`, `emergency_interference`, `unauthorized_exposure`, `screening_deadline_pattern` and `false_coverage`. All five counts must be zero to proceed.

```sh
python3 scripts/check-release.py "$review_folder" --trust "$trust_directory" --monitor
```

Monitoring requires both current files. The normal approval check also evaluates them if either is present. Current observations can halt rollout. Only a new signed decision can expand it. Retain the final 100% observation with the deployment record.

Before expanding, preserve the verified packet. In a new copy, put the previous `review.json` and all four detached `.sig` files under `prior/<percentage>/`. Retain earlier directories and keep the original evidence unchanged. For example, a 5% request needs `prior/1/review.json`, its four signatures and both `evidence/stage-1.json` and `evidence/stage-1.md`.

| Requested stage | Prior signed decisions | Required observations under `evidence/` |
| --- | --- | --- |
| 1% | None | Closed testing |
| 5% | 1% | JSON and Markdown for 1% |
| 25% | 1% and 5% | Both files for 1% and 5% |
| 100% | 1%, 5% and 25% | Both files for 1%, 5% and 25% |

Update `stage_percent` and the decision date. Run `--show-hashes` to include each earlier decision as `approval-<percentage>` and its completed JSON as `stage-<percentage>`. Review the updated record and collect fresh signatures. The checker revalidates every earlier Go, its evidence and all four signatures against the same trust directory. The build, final APK and signer must match. Approval dates must be in order. Missing decisions, a Hold, changed evidence or a signature from another stage block progression.

On any incident, **stop expansion immediately**. Record the event, affected digest, stage and owner. Operations adds the affected digest to the independent stop list. This blocks reuse of an earlier signed packet on subsequent checks, even without a current observation. Keep the list current wherever releases are checked. The checker runs locally and cannot withdraw a distribution.

Withdraw the affected distribution and preserve basic calling and Help. For screening, provide instructions to disable rejection or screening. Ship a corrected, upgrade-compatible build for offline defects. Rehearse the fix on controlled devices, repeat affected checks and require a new review. Neither consumer build has a remote disable switch. Future online features need separate server-side rollback and pilot automation needs expiring signed authorization. No such runtime capability is enabled here.
