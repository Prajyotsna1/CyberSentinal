# CyberSentinel Build 53

Android 12 or later, arm64. Standard, Connected, Lab, Guard and the private device Pilot use version code 53 and version names beginning with `1.28.0`. The offline Phone and Pilot exercises and standalone device Phone keep their separate versions.

## Try the offline checker

Paste these fictional examples in Home. English, Hindi, Marathi and Roman Hinglish work independently of the interface language. **Show observed cues** lists the labels the checker used. A label describes what a message says. It cannot verify a sender, an investment or an account.

| Example | What to look for |
| --- | --- |
| Guaranteed 15% monthly returns. | Caution about promised profits. |
| Guaranteed 15% monthly returns. Invest ₹500. | Danger from a promise paired with a request for money. |
| मुनाफा निकालने के लिए टैक्स भरें। | A demand for payment before withdrawal. |
| कर्ज मिळवण्यासाठी विमा शुल्क द्या. | A fee requested to obtain a loan. |
| Paid task ke liye wallet recharge karo. | An upfront payment to start work. |
| Daily 4 percent kamao. Pehle 1,00,000 dalo. | A promise of earnings paired with a deposit request. |
| You won a prize. Pay GST to collect it. | A prize that requires a payment. |
| Your parcel is on hold. Tell us your OTP to avoid cancellation. | The request for a private code uses the threat of cancellation. |
| Move your savings to a safe account. | A request to transfer money under a claim of safety. |
| Never transfer money to a safe account. | Protective advice. |

The new rules also recognize more ways to request a private code or remote access, including some mixed-script requests. Routine branch visits and notices of previously deducted fees no longer add a model warning on their own. A separate explicit demand can still warn. The rules apply to typed or shared messages, confirmed media and Practice. They leave [live call analysis](BUILD52.md), automatic ending, model weights and UPI payment direction unchanged. A receipt mismatch or PIN request to receive money retains priority.

The checker uses bounded phrase patterns. Unfamiliar wording, quotations, transcription errors and unrelated requests in one message can still cause misses or false warnings. For example, a courier asking for a delivery code can trigger Caution. A result of **No clear warning** does not establish that a message is safe.

## Compare checks saved on different days

1. On Home, check “Join our private trading group.” Choose **Review summary**. Keep the investment label and tap **Save**.
2. In fresh checks, try “Your withdrawal is frozen.” and “Pay the verification fee.” Review and save the relevant labels separately. For testing you can do this in one sitting.
3. In **Saved checks → All**, choose **Compare investment checks**. Select two or more summaries about the same offer. Tap **Same offer · Compare now**. The app uses save times, which can differ from message times.
4. Compare the invitation and withdrawal first. Use **Change selection** to include the later fee. Close and reopen the comparison to verify that the selection has cleared.

The comparison is optional and runs entirely on the phone. It considers only the displayed labels in the selected summaries. An invitation, early payout, promised gain or task offer followed by a withdrawal message prompts a check. A later demand for money after an offer or a withdrawal message raises a stronger warning. Equal timestamps do not establish order. If the labels show no sequence, the offer remains unverified.

The button appears with at least two eligible local checks. The comparison excludes imported or expired summaries, incomplete audio, protective advice and UPI payments marked as intended outgoing payments. It never identifies a sender, scans an inbox, stores links, changes the individual verdicts, syncs a comparison or adds one to a PDF. Existing local summaries stay encrypted with their original 30-day deadline. Saving new observations still requires review. The new labels are excluded from the experimental account format.

## Practice by topic

Open **Practice** from Home or Tips. The eight topics include paid tasks and loan fees. Each has a main pair and a second pair in all four languages. Choose **Treat it as a routine update** for a demand, then finish the pair. Practice suggests different examples for the most frequently missed topic. Recognizing its demand clears that suggestion. Choosing to verify an ordinary message carries no penalty.

Practice uses only your responses in this visit. Finishing a pair again does not increase the number of completed topics. **Reset practice**, leaving Practice or changing language clears progress. The 128 messages are fictional and use the same checker as Home. No answer, check history or contact data is stored by Practice.

## Reproduce the tests

Use the [Build 51 toolchain](BUILD51.md#reproduce-the-local-checks). The private device Pilot additionally requires an [initialized test host](M4_M5_BUILD46.md#build). The host script checks the four development files against existing ML data, runs the JVM and host suites, builds instrumentation, performs release lint, inspects packages and checks that evaluation messages are absent from application APKs and bundles.

```sh
ML_PYTHON=/path/to/training-venv/bin/python ./scripts/test-build53.sh
```

For a fast local check, run the following from the repository root.

```sh
python3 -B scripts/check-core-corpus.py
./gradlew --offline :app:testStandardDebugUnitTest \
    --tests '*CoreEvaluationTest' --tests '*Build53Test' \
    --tests '*InvestmentReviewTest' --tests '*PracticeTest'
```

For Android tests set `ANDROID_SERIAL` to a disposable arm64 emulator. The commands install debug APKs and use synthetic examples. The four contrast files are included in the instrumentation APK only.

```sh
./gradlew --offline :app:assembleStandardDebug :app:assembleStandardDebugAndroidTest
adb install -r app/build/outputs/apk/standard/debug/app-standard-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/standard/debug/app-standard-debug-androidTest.apk
base=com.example.scamcallmonitor
adb shell am instrument -w -e class "$base.MultilingualTest,$base.LocalHistoryTest,$base.PracticeFlowTest,$base.PracticeAccessibilityTest" \
    "$base.test/androidx.test.runner.AndroidJUnitRunner"
```

## Interpreting the results

The 400 synthetic messages comprise 50 scam and 50 ordinary or protective examples per language. They share scenario families and were used to develop the rules. The 240 synthetic payment cases cover receipt, payment, missing amount and invalid inputs. These results measure regressions. They cannot establish real-world accuracy. The [independent evaluation procedure](CORE_EVALUATION.md) remains separate. Physical testing, independent language review and production approval are outside this development preview.
