# Stage 2 independent review

Reviewed `ae2557686f3f009d9a30cf8d3f2fb33e3dc1e620`. Two findings survived, one was disproved and none were vetoed.

On OpenJDK 21 with Clojure 1.12.8 and SHA-256 checked locked JARs, Kaocha passed 7 tests and 33 assertions. Sorted ns-publics names and arities matched all eight entries in api-surface.before.txt before in-memory probes. Reviewed README callers, source, tests, dev namespace and package entry point. No external consumer execution is assumed. No sleep or child process exists in the tests. The 500 ms timeout is an option asserted by a mocked HTTP call. No victim sleep applies.

## F1 (survived) Mixed newlines delete sample data

core.clj:12-23,137-154 and core_test.clj:169-176

I varied the first two line endings independently before 1 in the paired Sample Input and Sample Output fixture. LF/LF, CRLF/LF and CRLF/CRLF returned "\n1". Only LF/CRLF returned "1". Hickory had already consumed LF and exposed "\r\n1", so strip-pre-newline removed a second newline before normalization. The README promises one markup newline and untrimmed samples. The existing loop repeats the same ending twice.

A single opening CRLF also leaves "\r\n1" in the tree. A downstream string check alone cannot distinguish the two inputs. Preserve the public Hickory document path, including callers that bypass fetch-page, and the shared text-content behavior.

## F2 (survived) Integer overflow masks a valid limit pair

core.clj:109-126 and core_test.clj:113-116

I tried 9223372036854775808 in each integer field separately. parse-task-page returned (nil, 512) for time overflow and (2, nil) for memory overflow, even with a subsequent 3 sec / 256 MB paragraph. Long/MAX_VALUE worked for memory. An unknown time yielded two nils alone and selected (3, 256) with the second paragraph. The digit pattern accepts overflow, parse-long returns nil and some stops on the truthy map.

The tests describe malformed limits as a pair of nils. Even allowing partial data on an isolated line does not explain skipping a complete pair. Preserve both keys, fractional seconds, language support and the page contents.

## F3 (disproved) The entrypoint docstring is low priority

core.clj:156-159 and flake.nix:33

The public variadic -main logs its arguments. The namespace uses gen-class and the package selects atcoder-parser.core as main-ns. The short description is accurate. No duplicate implementation, obsolete path or incorrect behavior follows from omitting the logging detail.

Leave the exported var, its metadata and invocation intact. A wording preference alone does not justify a change.

## Supplemental leads outside the audit counts

### 10wh.md (Reject the proposed replacement)

Hickory 0.7.8 compares tag names case-insensitively. For a Hickory element with :tag :P and text Time Limit: 3 sec / Memory Limit: 256 MB, the current parser returned (3, 256) and the proposed literal :p filter returned two nils. Parsed uppercase HTML itself normalizes to lowercase and passed. A caller supplying a tree directly can observe the difference.

### Timing (Early matches only)

I alternated batch order on pre-parsed documents with a 128 MiB heap, discarded six warmups and took median batch times over nine pairs. With 20 filler paragraphs from 10wh.md and 500 calls, current vs lazy took 19.18 vs 2.74 ms for first match, 20.53 vs 27.94 ms for last and 21.06 vs 29.69 ms for absent. With no filler and 2000 calls, 20.29 vs 15.69 ms fell below 1.5x. With 2000 fillers and 30 calls, 82.21 vs 0.117 ms confirmed the stress win. The faster early exit does not establish general equivalence or end-to-end savings.

### ci-wins.md (Insufficient evidence)

CI runs make test once. Local JAR verification omits remote cache restore and save costs. No measured Actions improvement supports a workflow change.

WORKFLOW_ACTIONS_LOCK_NEEDED: no
