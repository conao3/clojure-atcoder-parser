(ns atcoder-parser.core-test
  (:require
   [atcoder-parser.core :as parser]
   [babashka.http-client :as http]
   [clojure.test :refer [deftest is testing]]
   [hickory.core :as hickory]))

(defn- page [html]
  (-> html hickory/parse hickory/as-hickory))

(def ^:private task-list-html
  "<a href='/contests/demo/tasks/outside'>Outside the task table</a>
   <table>
     <tr><td class='text-center extra'><a href='/contests/demo/tasks/demo_a'>A</a></td></tr>
     <tr><td class='text-center'>
       <a href='https://atcoder.jp/contests/demo/tasks/demo_a'>A again</a>
       <a href='//AtCoder.jp/contests/demo/tasks/demo_b?lang=en#task-statement'>B</a>
       <a href='contests/demo/tasks/demo_c'>C</a>
       <a href='http://atcoder.jp/contests/demo/tasks/demo_d'>D</a>
       <a href='/contests/demo/tasks'>List</a>
       <a href='/contests/demo/tasks/..'>Parent page</a>
       <a href='/login'>Login</a>
       <a href='https://example.invalid/contests/demo/tasks/demo_e'>External</a>
       <a href='/contests/demo/tasks/bad%'>Malformed</a>
       <a href='mailto:help@example.invalid'>Email</a>
       <a href='#top'>Top</a>
       <a>Missing href</a>
     </td></tr>
     <tr><td><a href='/contests/demo/tasks/not-centered'>Not centered</a></td></tr>
   </table>")

(def ^:private task-html
  "<p>Time Limit is explained below.</p>
   <p>Time Limit: <strong>1.5</strong>&nbsp;sec / Memory Limit: 512 MiB</p>
   <div id='task-statement'><span class='lang'>
     <span class='lang-en'>
       <div class='part'><section><h3>Problem <em>Statement</em></h3>
         <p>Add <var>A</var> &amp; B.<br>Print the result.<!-- hidden --></p>
       </section></div>
       <section><h3>Sample Output 10</h3><pre>7</pre></section>
       <section><h3>Sample Input 2</h3><pre>  1 2\r\n\r\n3  \r\n</pre></section>
       <section><h3>Sample Input <span>10</span></h3><pre>4 3</pre></section>
       <section><h3>Sample Input 2</h3><pre>duplicate</pre></section>
       <section><h3>Sample Output 2</h3><pre>6<!-- hidden --></pre></section>
       <section><h3>Sample Input 3</h3><pre>8</pre></section>
       <section><h3>Sample Output 3</h3><p>no preformatted sample</p></section>
       <section><h3>Sample Input 0</h3><pre>ignored</pre></section>
       <section><h3>Sample Output 0</h3><pre>ignored</pre></section>
       <section><h3>Sample Input 999999999999999999999999</h3><pre>ignored</pre></section>
     </span>
     <span class='lang-ja'>
       <section><h3>問題文</h3><p>A と B を足す。</p></section>
       <section><h3>入力例</h3><pre>  </pre></section>
       <section><h3>出力例 1</h3><pre></pre></section>
       <section><h3>出力例 2</h3><pre>no matching input in Japanese</pre></section>
     </span>
   </span></div>
   <section><h3>Sample Output 3</h3><pre>outside the task statement</pre></section>")

(deftest parse-task-urls-test
  (is (= ["https://atcoder.jp/contests/demo/tasks/demo_a"
          "https://atcoder.jp/contests/demo/tasks/demo_b?lang=en#task-statement"
          "https://atcoder.jp/contests/demo/tasks/demo_c"
          "https://atcoder.jp/contests/demo/tasks/demo_d"]
         (parser/parse-task-urls (page task-list-html))))
  (is (empty? (parser/parse-task-urls (page "<p>No tasks</p>")))))

(deftest fetch-page-integration-test
  (let [url "https://atcoder.jp/contests/demo/tasks"
        opts {:headers {"Accept" "text/html"} :timeout 500}]
    (with-redefs [http/get (fn [actual-url actual-opts]
                            (is (= url actual-url))
                            (is (= opts actual-opts))
                            {:body task-list-html})]
      (is (= "https://atcoder.jp/contests/demo/tasks/demo_a"
             (first (parser/parse-task-urls (parser/fetch-page url opts))))))))

(deftest parse-task-page-test
  (let [obj (page task-html)]
    (testing "The one-argument API prefers Japanese, preserving the result shape"
      (let [{:keys [time-limit memory-limit contents] :as parsed} (parser/parse-task-page obj)]
        (is (= #{:time-limit :memory-limit :contents} (set (keys parsed))))
        (is (= 1.5 time-limit))
        (is (= 512 memory-limit))
        (is (= {:name "問題文" :contents "A と B を足す。"} (first contents)))
        (is (= parsed (parser/parse-task-page obj :ja)))))
    (testing "English chooses its own sections and preserves formatted heading text"
      (is (= {:name "Problem Statement" :contents "Add A & B.\nPrint the result."}
             (first (:contents (parser/parse-task-page obj :en)))))))
  (testing "English-only and older unlabelled statements have a default fallback"
    (doseq [html ["<div id='task-statement'><span class='lang-en'>
                    <section><h3>Title</h3>Body</section></span></div>"
                  "<div id='task-statement'><div class='part'>
                    <section><h3>Title</h3>Body</section></div></div>"]]
      (let [obj (page html)]
        (is (= [{:name "Title" :contents "Body"}] (parser/parse-task-contents obj)))
        (is (empty? (parser/parse-task-contents obj :ja))))))
  (testing "Unsupported language selections fail explicitly"
    (is (thrown-with-msg? clojure.lang.ExceptionInfo #"Expected :auto, :ja, or :en"
                          (parser/parse-task-page (page "") :fr)))))

(deftest parse-task-limit-test
  (testing "The unchanged whole-number MB form returns longs"
    (let [limits (parser/parse-task-limit (page "<p>Time Limit: 2 sec / Memory Limit: 1024 MB</p>"))]
      (is (= {:time-limit 2 :memory-limit 1024} limits))
      (is (every? integer? (vals limits)))))
  (testing "Pages served in Japanese use Japanese limit labels"
    (is (= {:time-limit 2 :memory-limit 1024}
           (parser/parse-task-limit
            (page "<p>\n\t実行時間制限: 2 sec / メモリ制限: 1024 MiB\n</p>"))))
    (is (= {:time-limit 2.5 :memory-limit 256}
           (parser/parse-task-limit (page "<p>実行時間制限: 2.5 sec / メモリ制限: 256 MB</p>")))))
  (testing "An overflowing integer invalidates the pair and allows a later match"
    (doseq [invalid ["<p>Time Limit: 9223372036854775808 sec / Memory Limit: 512 MB</p>"
                     "<p>Time Limit: 2 sec / Memory Limit: 9223372036854775808 MB</p>"]]
      (is (= {:time-limit nil :memory-limit nil :contents []}
             (parser/parse-task-page (page invalid))))
      (is (= {:time-limit 3 :memory-limit 256 :contents []}
             (parser/parse-task-page
              (page (str invalid "<p>Time Limit: 3 sec / Memory Limit: 256 MB</p>")))))))
  (testing "Missing or malformed limits keep both keys with nil values"
    (doseq [html ["" "<p>Time Limit: unknown / Memory Limit: 512 MB</p>"]]
      (is (= {:time-limit nil :memory-limit nil :contents []}
             (parser/parse-task-page (page html)))))))

(def ^:private sibling-heading-html
  "<div id='task-statement'>\r
   <h3>問題文</h3>\r
   <section>\r\nA を出力せよ。\r\n</section>\r
   <div class='part'>\r
   <h3>入力例 1</h3>\r
   <!-- sample -->\r
   <section>\r
   <pre class='prettyprint linenums'>\r\n3 2\r\n2 2\r\n</pre>\r
   </section>\r
   </div>\r
   <h3>出力例 1</h3>\r
   <section>\r
   <pre class='prettyprint linenums'>\r\n12\r\n</pre>\r
   <pre>explanation</pre>\r
   </section>\r
   <h3>Notes</h3><p>Not a section.</p>\r
   <section>No heading</section>\r
   </div>")

(deftest sibling-heading-test
  (let [obj (page sibling-heading-html)]
    (testing "A heading directly before a section names it"
      (is (= [{:name "問題文" :contents "A を出力せよ。"}
              {:name "入力例 1" :contents "3 2\n2 2"}]
             (take 2 (parser/parse-task-contents obj))))
      (is (= {:name nil :contents "No heading"}
             (last (parser/parse-task-contents obj)))))
    (testing "Samples pair up without the markup newline that opens each block"
      (is (= [{:number 1 :input "3 2\n2 2\n" :output "12\n"}]
             (parser/parse-samples obj)))))
  (testing "A preceding heading wins over a heading nested in the section"
    (is (= [{:name "Problem Statement" :contents "Body\nConstraints"}]
           (parser/parse-task-contents
            (page "<div id='task-statement'><h3>Problem Statement</h3>
                   <section>Body<br><div><h3>Constraints</h3></div></section></div>"))))))

(deftest text-content-test
  (is (= "one\ntwo\nthree" (parser/text-content " \rone\r\ntwo\rthree  ")))
  (is (= "converted" (parser/text-content {:value " converted "} :value))))

(deftest mixed-newlines-test
  (let [html (str "<div id='task-statement'>"
                  "<section><h3>Sample Input</h3><pre>\n\r\n1</pre></section>"
                  "<section><h3>Sample Output</h3><pre>\r\n\n2</pre></section>"
                  "</div>")]
    (with-redefs [http/get (fn [_ _] {:body html})]
      (is (= [{:number 1 :input "\n1" :output "\n2"}]
             (parser/parse-samples (parser/fetch-page "https://atcoder.jp/" {})))))))

(deftest parse-samples-test
  (let [obj (page task-html)]
    (testing "Pairs are sorted numerically, keep whitespace, and skip invalid or incomplete pairs"
      (is (= [{:number 2 :input "  1 2\n\n3  \n" :output "6"}
              {:number 10 :input "4 3" :output "7"}]
             (parser/parse-samples obj :en))))
    (testing "Unnumbered headings are sample 1, and empty preformatted samples are valid"
      (is (= [{:number 1 :input "  " :output ""}]
             (parser/parse-samples obj)
             (parser/parse-samples obj :ja))))
    (testing "Only the first newline after a pre tag is markup, for LF and CRLF pages alike"
      (doseq [newline ["\n" "\r\n"]]
        (is (= [{:number 1 :input "\n1\n" :output "2\n"}]
               (parser/parse-samples
                (page (str "<div id='task-statement'>"
                           "<section><h3>Sample Input 1</h3><pre>" newline newline "1" newline "</pre></section>"
                           "<section><h3>Sample Output 1</h3><pre>" newline "2" newline "</pre></section>"
                           "</div>")))))))
    (is (= [] (parser/parse-samples (page ""))))))
