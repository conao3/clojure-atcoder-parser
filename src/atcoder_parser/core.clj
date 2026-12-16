(ns atcoder-parser.core
  (:require
   [babashka.http-client :as http]
   [clojure.string :as str]
   [clojure.tools.logging :as log]
   [hickory.core :as hickory]
   [hickory.select :as hs])
  (:import (java.net URI))
  (:gen-class))

(defn- node-text [obj skip]
  (cond
    (and (some? skip) (identical? obj skip)) nil
    (= :comment (:type obj)) nil
    (= :br (:tag obj)) "\n"
    (map? obj) (apply str (map #(node-text % skip) (:content obj)))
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

(defn- statement-sections [obj lang]
  (let [statement (first (hs/select (hs/id :task-statement) obj))
        sections (fn [language-class]
                   (when statement
                     (seq (hs/select (hs/descendant
                                      (hs/class language-class)
                                      (hs/tag :section))
                                     statement))))]
    (case lang
      :ja (sections :lang-ja)
      :en (sections :lang-en)
      :auto (or (sections :lang-ja)
                (sections :lang-en)
                (when statement (hs/select (hs/tag :section) statement)))
      (throw (ex-info "Expected :auto, :ja, or :en" {:lang lang})))))

(defn- section-heading [section]
  (first (hs/select (hs/tag :h3) section)))

(defn parse-task-contents
  "Parse statement sections in :ja, :en, or :auto (Japanese preferred)."
  ([obj] (parse-task-contents obj :auto))
  ([obj lang]
   (map (fn [section]
          (let [heading (section-heading section)]
            {:name (some-> heading text-content)
             :contents (text-content section #(node-text % heading))}))
        (statement-sections obj lang))))

(def ^:private task-limit-pattern
  #"(?U)Time Limit:\s*([0-9]+(?:\.[0-9]+)?)\s*sec\s*/\s*Memory Limit:\s*([0-9]+)\s*Mi?B\b")

(defn parse-task-limit
  "Return the printed time (seconds) and memory (MB or MiB) limits, or nil values."
  [obj]
  (or (some (fn [p]
              (when-let [[_ seconds memory] (re-find task-limit-pattern (text-content p))]
                {:time-limit ((if (str/includes? seconds ".") parse-double parse-long) seconds)
                 :memory-limit (parse-long memory)}))
            (hs/select (hs/tag :p) obj))
      {:time-limit nil :memory-limit nil}))

(defn parse-task-page
  "Parse the time and memory limits and statement sections."
  ([obj] (parse-task-page obj :auto))
  ([obj lang]
   (assoc (parse-task-limit obj) :contents (parse-task-contents obj lang))))

(defn- numbered-sample [section]
  (when-let [heading (section-heading section)]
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
