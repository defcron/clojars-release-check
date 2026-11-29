(ns clojars-check
  (:require [babashka.http-client :as http]
            [cheshire.core :as json]
            [clojure.edn :as edn]
            [clojure.string :as str])
  (:import [java.security MessageDigest]))

(def max-bytes (* 16 1024 1024))
(def repo "https://repo.clojars.org")

(defn validate [{:keys [group artifact version sha256] :as contract}]
  (when-not (and (map? contract)
                 (string? group)
                 (re-matches #"[A-Za-z0-9_-]+(?:\.[A-Za-z0-9_-]+)*" group)
                 (string? artifact)
                 (re-matches #"[A-Za-z0-9_][A-Za-z0-9_.-]*" artifact)
                 (string? version)
                 (re-matches #"[A-Za-z0-9_][A-Za-z0-9_.-]*" version)
                 (not (str/ends-with? (str/upper-case version) "-SNAPSHOT"))
                 (map? sha256)
                 (= #{:jar :pom} (set (keys sha256)))
                 (every? #(and (string? %) (re-matches #"[0-9a-f]{64}" %))
                         (vals sha256)))
    (throw (ex-info "Supply a fixed group, artifact and version with lowercase JAR and POM SHA-256 pins." {})))
  contract)

(defn digest-stream [stream]
  (let [digest (MessageDigest/getInstance "SHA-256")
        buffer (byte-array 16384)]
    (loop [total 0]
      (let [n (.read stream buffer)]
        (if (neg? n)
          {:bytes total :observed (apply str (map #(format "%02x" (bit-and 0xff %)) (.digest digest)))}
          (let [next-total (+ total n)]
            (when (> next-total max-bytes)
              (throw (ex-info "Artifact exceeds the 16 MiB verification limit." {})))
            (.update digest buffer 0 n)
            (recur next-total)))))))

(defn check-file [base [kind expected]]
  (let [url (str base "." (name kind))]
    (try
      (let [{:keys [status body]} (http/get url {:as :stream
                                               :throw false
                                               :redirect-policy :never
                                               :timeout 10000})]
        (with-open [stream body]
          (if (= 200 status)
            (let [{:keys [observed bytes]} (digest-stream stream)]
              {:kind kind :url url :status status :expected expected
               :observed observed :bytes bytes
               :result (if (and (pos? bytes) (= expected observed)) :pass :mismatch)})
            {:kind kind :url url :status status :result :unverified})))
      (catch Exception error
        {:kind kind :url url :result :unverified :error (ex-message error)}))))

(defn check-release [{:keys [group artifact version sha256]}]
  (let [base (str repo "/" (str/replace group "." "/") "/"
                  artifact "/" version "/" artifact "-" version)
        checks (mapv #(check-file base %) (sort-by key sha256))
        results (set (map :result checks))]
    {:coordinate (str group "/" artifact)
     :version version
     :result (cond
               (contains? results :mismatch) :mismatch
               (contains? results :unverified) :unverified
               :else :pass)
     :checks checks}))

(defn run [args]
  (if (= 1 (count args))
    (let [report (try
                   (-> (first args) slurp edn/read-string validate check-release)
                   (catch Exception error
                     {:result :unverified :error (ex-message error)}))]
      (println (json/generate-string report {:pretty true}))
      ({:pass 0 :mismatch 2 :unverified 3} (:result report)))
    (do
      (binding [*out* *err*] (println "Usage: bb clojars_check.clj CONTRACT.edn"))
      3)))

(System/exit (run *command-line-args*))
