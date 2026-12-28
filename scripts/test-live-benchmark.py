"""Exercise the Build 52 benchmark parser with synthetic status rows."""
import runpy
import unittest
from pathlib import Path

summarize = runpy.run_path(str(Path(__file__).with_name("benchmark-live.py")))["summarize"]


def fixture(mode="paired", charging=False):
    def sample(path, n=0, t=100, charge=200):
        return f"speech,{path},{n},{t},88,55,0,{charge},{str(charging).lower()}"

    rows = ["speech,path,index,wallMs,cpuMs,pssKiB,thermal,chargeUAh,charging",
            sample("start"), sample("prepare"), sample("verify"), sample("load")]
    for i in range(20):
        for path in ("call", "file"):
            if mode in ("paired", path):
                rows.append(sample(path, i, 2000 if i == 4 else 100 + i))
    rows.append(sample("finish", charge=185))
    rows.extend(sample("long", i) for i in [8, 12, 20])
    rows.extend([sample("release"), "OK (1 test)"])
    return "\n".join(rows)


class BenchmarkTest(unittest.TestCase):
    def test_paired_percentile_and_deadline(self):
        result = summarize(fixture(), 20, "paired")
        self.assertEqual(result["call"]["p95_ms"], 119)
        self.assertEqual(result["call"]["deadline_misses"], 1)
        self.assertEqual(result["file"]["max_ms"], 2000)
        self.assertIsNone(result["charge_used_uah"])

    def test_long_read_misses_are_separate_even_when_short_reads_pass(self):
        raw = fixture().replace("call,4,2000,", "call,4,1999,")
        for seconds, ms in [(8, 1999), (12, 2000), (20, 3400)]:
            raw = raw.replace(f"long,{seconds},100,", f"long,{seconds},{ms},")
        result = summarize(raw, 20, "paired")
        self.assertEqual(result["call"]["deadline_misses"], 0)
        self.assertEqual(result["long_deadline_misses"], 2)
        self.assertNotIn("long_deadline_misses", summarize(fixture("call"), 20, "call"))

    def test_unplugged_single_path_charge_only(self):
        self.assertEqual(summarize(fixture("call"), 20, "call")["charge_used_uah"], 15)
        self.assertIsNone(summarize(fixture("file", True), 20, "file")["charge_used_uah"])
        unavailable = fixture("file").replace(",200,false", ",-2147483648,false")
        self.assertIsNone(summarize(unavailable, 20, "file")["charge_used_uah"])

    def test_missing_or_duplicate_sample_or_failed_suite_is_rejected(self):
        for label in ("call,7", "long,20", "OK (1 test)"):
            with self.assertRaises(ValueError):
                summarize(fixture().replace(label, "unexpected,1"), 20, "paired")
        with self.assertRaises(ValueError):
            summarize(fixture().replace("call,2,", "call,1,"), 20, "paired")


if __name__ == "__main__":
    unittest.main()
