# Stage 1 audit

Full review of src/atcoder_parser/core.clj, test/atcoder_parser/core_test.clj, dev/user.clj, .dir-locals.el. Findings await independent verification.

## F1  Mixed newlines lose a leading blank sample line

`src/atcoder_parser/core.clj:12-15, 22-23, 137`

In #task-statement, pair Sample Input and Sample Output sections with <pre>\n\r\n1</pre> and <pre>2</pre> (escapes denote line endings). parse-samples returns input "1". Expected "\n1" after dropping only the opening LF and normalizing CRLF. Hickory consumes LF and strip-pre-newline removes the remaining CRLF. The tests at core_test.clj:169-176 use identical line endings within each case.

## F2  An out-of-range integer produces a partial limit pair

`src/atcoder_parser/core.clj:115-120`

For <p>Time Limit: 2 sec / Memory Limit: 9223372036854775808 MB</p>, parse-task-limit returns {:time-limit 2, :memory-limit nil}. The regex accepts the digits but parse-long returns nil. The map is truthy, so some also skips any later valid line. The malformed-input expectation at core_test.clj:113-116 is two nil values when no valid line exists.

## F3  The -main docstring repeats the function role

`src/atcoder_parser/core.clj:156-159`

“The entrypoint.” gives no information about logging the supplied arguments. The function itself is the main namespace entry point configured in flake.nix.

## Other checks

No findings for unfailable tests, redundant wrappers, dead legacy paths, duplicated logic, fixed sleeps. Each test checks a result, exception or HTTP call argument. The page helper constructs real Hickory trees. Explicit and default language calls exercise distinct dispatch paths. Both heading layouts are documented. No child processes or cancellation delays appear in the tests.

All ten runs passed. See baseline.json for timings and api-surface.before.txt for the sorted public vars and arglists from ns-publics.
