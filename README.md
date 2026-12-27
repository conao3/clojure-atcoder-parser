<p align="center"><img src="docs/assets/banner.png" alt="atcoder-parser: Clojure library that reads AtCoder pages for tasks, problems and sample tests" width="880"></p>
<p align="center"><strong>Clojure library that reads AtCoder pages for tasks, problems and sample tests</strong></p>
<p align="center"><a href="LICENSE"><img src="https://img.shields.io/github/license/conao3/clojure-atcoder-parser" alt="License"></a> <a href="https://github.com/conao3/clojure-atcoder-parser/stargazers"><img src="https://img.shields.io/github/stars/conao3/clojure-atcoder-parser?style=flat" alt="GitHub stars"></a></p>
<p align="center"><a href="#quick-start">Quick Start</a> | <a href="#example">Example</a> | <a href="#capabilities">Capabilities</a> | <a href="#development">Development</a> | <a href="#license">License</a></p>

Copying sample inputs, outputs, and limits from AtCoder problem pages by hand slows down local testing and custom judge scripts. `atcoder-parser` fetches and parses AtCoder contest and task HTML pages into plain Clojure maps using Hickory and `babashka.http-client`.

## Quick Start

Clone the repository and add it as a `:local/root` dependency in your `deps.edn`:

```bash
git clone https://github.com/conao3/clojure-atcoder-parser.git
```

```edn
{:deps
 {com.conao3/atcoder-parser {:local/root "./clojure-atcoder-parser"}}}
```

## Example

Fetch a task page and extract its limits, statement sections, and sample test cases:

```clojure
(require '[conao3.atcoder-parser :as parser])

(def html (parser/fetch-page "https://atcoder.jp/contests/abc001/tasks/abc001_1"))
(def task (parser/parse-task-page html :en))
(def samples (parser/parse-samples (:contents task)))
```

`parse-task-page` returns a structured map, and `parse-samples` extracts numbered test pairs:

```edn
{:time-limit "2 sec"
 :memory-limit "64 MB"
 :contents [...]}

[{:number 1
  :input "15\n10\n"
  :output "5\n"}]
```

## Capabilities

- **`fetch-page`**: Downloads raw HTML from an AtCoder contest or task URL via `babashka.http-client`.
- **`parse-task-urls`**: Extracts task URLs from a contest task list page.
- **`parse-task-page`**: Parses a task page with `:auto`, `:ja`, or `:en` language selection into `{:time-limit :memory-limit :contents}`.
- **`parse-task-contents` and `parse-samples`**: Splits problem sections and returns sample cases as `[{:number :input :output}]`.

## Development

Run the test suite with:

```bash
make test
```

## License

Apache-2.0. See [LICENSE](LICENSE) for details. Copyright (c) conao3.
