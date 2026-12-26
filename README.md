<p align="center"><img src="docs/assets/banner.png" alt="atcoder-parser: Clojure library that reads AtCoder pages for tasks, problems and sample tests" width="880"></p>
<p align="center"><strong>Clojure library that reads AtCoder pages for tasks, problems and sample tests</strong></p>
<p align="center"><a href="LICENSE"><img src="https://img.shields.io/github/license/conao3/clojure-atcoder-parser" alt="License"></a> <a href="https://github.com/conao3/clojure-atcoder-parser/stargazers"><img src="https://img.shields.io/github/stars/conao3/clojure-atcoder-parser?style=flat" alt="GitHub stars"></a></p>
<p align="center"><a href="#installation">Install</a> | <a href="#usage">Usage</a> | <a href="#license">License</a></p>
<h1>atcoder-parser</h1>

A Clojure library for parsing AtCoder contest pages. Extracts task URLs, problem statements, constraints, and test cases from AtCoder's HTML pages.

## Features

- Extract distinct task URLs from AtCoder contest task lists
- Parse task limits and Japanese or English statement sections
- Extract numbered sample input/output pairs with whitespace preserved

## Requirements

- Clojure 1.12+
- Clojure CLI (deps.edn)

## Installation

With a checkout at `./clojure-atcoder-parser`, add it to your `deps.edn`:

```clojure
{:deps
 {io.github.conao3/clojure-atcoder-parser {:local/root "./clojure-atcoder-parser"}}}
```

## Usage

### Fetching Task URLs from a Contest

```clojure
(require '[atcoder-parser.core :refer [fetch-page parse-task-urls]])

(-> (fetch-page "https://atcoder.jp/contests/abc378/tasks" {})
    parse-task-urls)
;; => ("https://atcoder.jp/contests/abc378/tasks/abc378_a"
;;     "https://atcoder.jp/contests/abc378/tasks/abc378_b"
;;     "https://atcoder.jp/contests/abc378/tasks/abc378_c"
;;     "https://atcoder.jp/contests/abc378/tasks/abc378_d"
;;     "https://atcoder.jp/contests/abc378/tasks/abc378_e"
;;     "https://atcoder.jp/contests/abc378/tasks/abc378_f"
;;     "https://atcoder.jp/contests/abc378/tasks/abc378_g")
```

### Parsing a Task Page

```clojure
(require '[atcoder-parser.core :refer [fetch-page parse-task-page]])

(-> (fetch-page "https://atcoder.jp/contests/abc378/tasks/abc378_a" {})
    (parse-task-page :en))
;; => {:time-limit 2
;;     :memory-limit 1024
;;     :contents ({:name "Problem Statement" :contents "..."}
;;                {:name "Constraints" :contents "..."}
;;                {:name "Input" :contents "..."}
;;                {:name "Output" :contents "..."}
;;                {:name "Sample Input 1" :contents "..."}
;;                {:name "Sample Output 1" :contents "..."})}
```

### Extracting Samples from Local HTML

Pass a Hickory document to the parsers to work offline. Normalize line endings
before parsing, as `fetch-page` does. Otherwise Hickory can discard the opening
LF of a `<pre>` block and leave a following CRLF indistinguishable from markup.

```clojure
(require '[atcoder-parser.core :as atcoder]
         '[clojure.string :as str]
         '[hickory.core :as hickory])

(def task
  (-> (str "<div id='task-statement'><div class='lang-en'>"
           "<section><h3>Sample Input 1</h3><pre>1 2\n</pre></section>"
           "<section><h3>Sample Output 1</h3><pre>3\n</pre></section>"
           "</div></div>")
      (str/replace #"\r\n?" "\n")
      hickory/parse
      hickory/as-hickory))

(atcoder/parse-samples task :en)
;; => [{:number 1 :input "1 2\n" :output "3\n"}]
```

## API Reference

### `fetch-page`

```clojure
(fetch-page url opts)
```

Fetches a URL and parses the HTML into a Hickory data structure. The `opts` parameter is passed directly to the HTTP client.

### `parse-task-urls`

```clojure
(parse-task-urls hickory-obj)
```

Returns distinct HTTPS AtCoder task URLs in page order. Missing, malformed,
non-task, and off-site links are ignored.

### `parse-task-page`

```clojure
(parse-task-page hickory-obj)
(parse-task-page hickory-obj lang)
```

Returns a map containing:

- `:time-limit`: time limit in seconds (may be fractional)
- `:memory-limit`: numeric memory limit as shown on the page (MB or MiB)
- `:contents`: section maps in page order, with the heading as `:name`
  (or `nil` if there is none) and the section text as `:contents`. The heading
  is the `h3` directly before the section, or else the first `h3` inside it

English and Japanese limit lines are recognized. Both limit values are `nil`
if the page has no recognizable limit line. By
default (`:auto`), the parser prefers Japanese sections, falls back to English,
then to sections without either language wrapper. Pass `:ja` or `:en` to select
only that language. If that version is absent, `:contents` is empty.
Call `parse-task-contents` with the same arguments to get just the sections.

### `parse-samples`

```clojure
(parse-samples hickory-obj)
(parse-samples hickory-obj lang)
```

Returns a vector of complete sample pairs with `:number`, `:input`, and `:output`,
sorted by number. Language selection works as in `parse-task-page`. Unnumbered
sample headings count as sample 1. The first preformatted block for each side
is used; samples missing either side are omitted. Line endings are normalized
to LF, but sample text is not trimmed. As in HTML, a newline directly after
the `<pre>` tag is not part of the sample.

## Development

```bash
# Run tests (no AtCoder connection required)
make test

# Start REPL with dev alias
clojure -M:dev
```

## License

This project is open source.
