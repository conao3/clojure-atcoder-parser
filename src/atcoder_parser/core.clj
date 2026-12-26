(ns atcoder-parser.core
  (:require
   [babashka.http-client :as http]
   [clojure.string :as str]
   [clojure.tools.logging :as log]
   [clojure.zip :as zip]
   [hickory.core :as hickory]
   [hickory.select :as hs])
  (:import (java.net URI))
  (:gen-class))

(defn- strip-pre-newline
  "Drop the markup newline after a pre tag. The HTML parser drops only LF."
  [s]
  (str/replace-first s #"\A\r\n?" ""))

(defn- node-text [obj skip]
  (cond
    (and (some? skip) (identical? obj skip)) nil
    (= :comment (:type obj)) nil
    (= :br (:tag obj)) "\n"
    (map? obj) (cond-> (apply str (map #(node-text % skip) (:content obj)))
                 (= :pre (:tag obj)) strip-pre-newline)
    :else obj))

(defn- normalize-newlines [s]
  (str/replace (str s) #"\r\n?" "\n"))

(defn text-content
  ([obj] (text-content obj #(node-text % nil)))
  ([obj f]
   (-> (f obj)
       normalize-newlines
       str/trim)))

(defn fetch-page [url opts]
  (-> url
      (http/get opts)
      :body
      ;; Hickory consumes an opening LF in <pre>, losing evidence of mixed endings.
      normalize-newlines
      hickory/parse
      hickory/as-hickory))

(def ^:private ^URI atcoder-origin (URI/create "https://atcoder.jp/"))

(defn- task-url [href]
  (when (string? href)
    (try
      (let [url (.normalize (.resolve atcoder-origin (URI/create (str/trim href))))
            path (.getRawPath url)]
        (when (and (= "atcoder.jp" (some-> (.getHost url) str/lower-case))
                   (#{"http" "https"} (some-> (.getScheme url) str/lower-case))
                   (nil? (.getRawUserInfo url))
                   (= -1 (.getPort url))
                   (re-matches #"/contests/[^/]+/tasks/[^/]+/?" path))
          (str "https://atcoder.jp" path
               (when-some [query (.getRawQuery url)] (str "?" query))
               (when-some [fragment (.getRawFragment url)] (str "#" fragment)))))
      (catch IllegalArgumentException _
        nil))))

(defn parse-task-urls
  "Return the distinct AtCoder task URLs in page order."
  [obj]
  (->> obj
       (hs/select
        (hs/descendant
         (hs/and (hs/tag :td) (hs/class :text-center))
         (hs/tag :a)))
       (keep (comp task-url :href :attrs))
       distinct))

(defn- section-with-heading
  "Pair a section with the h3 directly before it, or else its first nested h3."
  [loc]
  (let [section (zip/node loc)
        previous (some-> (hs/left-of-node-type loc :element) zip/node)]
    {:section section
     :heading (if (= :h3 (:tag previous))
                previous
                (first (hs/select (hs/tag :h3) section)))}))

(defn- statement-sections [obj lang]
  (let [statement (first (hs/select (hs/id :task-statement) obj))
        select-sections (fn [selector]
                          (when statement
                            (seq (map section-with-heading
                                      (hs/select-locs selector statement)))))
        sections (fn [language-class]
                   (select-sections (hs/descendant
                                     (hs/class language-class)
                                     (hs/tag :section))))]
    (case lang
      :ja (sections :lang-ja)
      :en (sections :lang-en)
      :auto (or (sections :lang-ja)
                (sections :lang-en)
                (select-sections (hs/tag :section)))
      (throw (ex-info "Expected :auto, :ja, or :en" {:lang lang})))))

(defn parse-task-contents
  "Parse statement sections in :ja, :en, or :auto (Japanese preferred)."
  ([obj] (parse-task-contents obj :auto))
  ([obj lang]
   (map (fn [{:keys [section heading]}]
          {:name (some-> heading text-content)
           :contents (text-content section #(node-text % heading))})
        (statement-sections obj lang))))

(def ^:private task-limit-pattern
  #"(?U)(?:Time Limit|実行時間制限):\s*([0-9]+(?:\.[0-9]+)?)\s*sec\s*/\s*(?:Memory Limit|メモリ制限):\s*([0-9]+)\s*Mi?B\b")

(defn parse-task-limit
  "Return the printed time (seconds) and memory (MB or MiB) limits, or nil values."
  [obj]
  (or (some (fn [p]
              (when-let [[_ seconds memory] (re-find task-limit-pattern (text-content p))]
                (when-let [time-limit ((if (str/includes? seconds ".") parse-double parse-long) seconds)]
                  (when-let [memory-limit (parse-long memory)]
                    {:time-limit time-limit :memory-limit memory-limit}))))
            (hs/select (hs/tag :p) obj))
      {:time-limit nil :memory-limit nil}))

(defn parse-task-page
  "Parse the time and memory limits and statement sections."
  ([obj] (parse-task-page obj :auto))
  ([obj lang]
   (assoc (parse-task-limit obj) :contents (parse-task-contents obj lang))))

(defn- numbered-sample [{:keys [section heading]}]
  (when heading
    (when-let [[_ label number] (re-matches
                                 #"(?U)(Sample Input|Sample Output|入力例|出力例)(?:\s*([0-9]+))?"
                                 (text-content heading))]
      (when-let [number (if number (parse-long number) 1)]
        (when-let [sample (and (pos? number) (first (hs/select (hs/tag :pre) section)))]
          [number
           (if (#{"Sample Input" "入力例"} label) :input :output)
           (normalize-newlines (node-text sample nil))])))))

(defn parse-samples
  "Return complete numbered sample input/output pairs in numeric order.
  Select a language as in parse-task-page. Sample text is not trimmed."
  ([obj] (parse-samples obj :auto))
  ([obj lang]
   (->> (statement-sections obj lang)
        (keep numbered-sample)
        (reduce (fn [samples [number kind value]]
                  (if (contains? (get samples number) kind)
                    samples
                    (assoc-in samples [number kind] value)))
                (sorted-map))
        (keep (fn [[number sample]]
                (when (= 2 (count sample))
                  (assoc sample :number number))))
        vec)))

(defn -main
  "The entrypoint."
  [& args]
  (log/info args))
