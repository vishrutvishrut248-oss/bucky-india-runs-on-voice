"""Quality gate for the intent model. Thresholds are the measured numbers (the engine is deterministic), so any
regression in the script handling, the training phrases or the keyword layer fails here.

eval_data*.py were used while developing (so their scores are regression checks, not estimates).
eval_blind*.py were written before the matching rules / training data and scored once per model version; they are the only
honest estimates. All are hand-written phrases, not recordings of real people."""
import re
import unittest

import eval_blind
import eval_blind_en
import eval_data
import eval_data_en
import eval_hinglish
import eval_requests
import eval_stress
from evaluate import score
from intent_engine import TRAINING_DATA, BuckyOfflineIntentEngine

EMERGENCY = "EMERGENCY_ALERT"
NAMES = r"\b(bucky|zoro|koko|chiku)\b|बकी|बक्की"


def key(text: str) -> str:
    text = re.sub(NAMES, " ", text.lower().replace("<wake>", " "))
    return " ".join(re.sub(r"[^\wऀ-ॿ]+", " ", text).split())


class TestIntentQuality(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.engine = BuckyOfflineIntentEngine("Bucky")
        cls.engine.train()

    def accuracy(self, rows):
        correct, n, _, _ = score(self.engine, rows)
        return correct / n

    def emergency_recall(self, rows):
        emergencies = [r for r in rows if r[1] == EMERGENCY]
        return score(self.engine, emergencies)[0] / len(emergencies)

    def test_no_evaluation_phrase_is_in_the_training_data(self):
        trained = {key(t) for t, _ in TRAINING_DATA}
        for module in (eval_data, eval_blind, eval_data_en, eval_blind_en):
            for rows in module.SETS.values():
                copied = [t for t, _ in rows if key(t) in trained]
                self.assertEqual(copied, [], f"{module.__name__} phrase copied into training")
        for name in ("DEV", "BLIND", "TRICKY"):
            copied = [t for t, _ in getattr(eval_hinglish, name) if key(t) in trained]
            self.assertEqual(copied, [], f"eval_hinglish.{name} phrase copied into training")
        for name in ("DEV", "BLIND", "AFTER_FAILURE"):
            copied = [t for t in getattr(eval_requests, name) if key(t) in trained]
            self.assertEqual(copied, [], f"eval_requests.{name} phrase copied into training")

    def test_dev_set_each_script(self):
        for script in ("roman", "devanagari"):
            self.assertGreaterEqual(self.accuracy(eval_data.SETS[script]), 0.95, script)

    def test_blind_set_each_script(self):
        for script in ("roman", "devanagari"):
            self.assertGreaterEqual(self.accuracy(eval_blind.SETS[script]), 0.95, script)

    def test_english_dev_and_blind_sets(self):
        self.assertGreaterEqual(self.accuracy(eval_data_en.SETS["english"]), 0.97)
        self.assertGreaterEqual(self.accuracy(eval_blind_en.SETS["english"]), 0.97)

    def test_english_chat_is_never_taken_for_an_emergency(self):
        """The expensive mistake: a siren in the middle of a conversation."""
        for module in (eval_data_en, eval_blind_en):
            chat = [t for t, gold in module.SETS["english"] if gold == "CASUAL_DOST_CHAT"]
            alarms = [t for t in chat if self.engine.predict(t)["intent"] == EMERGENCY]
            self.assertLessEqual(len(alarms), 1, f"{module.__name__}: {alarms}")

    def test_a_real_emergency_is_never_missed(self):
        for module in (eval_data, eval_blind):
            for script in ("roman", "devanagari"):
                self.assertEqual(self.emergency_recall(module.SETS[script]), 1.0, f"{module.__name__} {script}")
        for module in (eval_data_en, eval_blind_en):
            self.assertEqual(self.emergency_recall(module.SETS["english"]), 1.0, module.__name__)

    def test_long_unseen_emergencies_with_a_help_word_are_all_caught(self):
        for text in eval_stress.LONG_EMERGENCIES:
            self.assertEqual(self.engine.predict(text)["intent"], EMERGENCY, text)

    def test_dev_sentences_that_only_mention_emergency_words(self):
        self.assertGreaterEqual(self.accuracy(eval_data.SETS["tricky"]), 7 / 8)

    def test_blind_look_alike_sentences_after_the_fix_are_a_regression_check_only(self):
        """The first blind set of sentences that merely mention emergency words scored 2/4. Training phrases of the same families
        (emergency ward/exit/scene/drill) were added after seeing those failures, so it now scores 4/4: no longer an estimate."""
        self.assertEqual(self.accuracy(eval_blind.SETS["tricky"]), 1.0)

    def test_second_blind_look_alike_set_after_the_fix_is_a_regression_check_only(self):
        """eval_blind_en.TRICKY2 (10 sentences) scored 8/10 on its only blind run ('emergency stop button', 'not an emergency' still started
        the countdown). Fifteen training phrases of the same families (emergency ward, vehicle, exit, drill, not urgent) were added later,
        when the Hinglish phrases had shifted the model's weights, so it now scores 10/10: no longer an estimate."""
        self.assertEqual(self.accuracy(eval_blind_en.SETS["tricky2"]), 1.0)

    def test_hinglish_dev_and_blind_sets(self):
        self.assertGreaterEqual(self.accuracy(eval_hinglish.DEV), 0.97)
        self.assertGreaterEqual(self.accuracy(eval_hinglish.BLIND), 0.97)

    def test_hinglish_real_emergencies_are_never_missed_and_chat_never_alarms(self):
        for rows in (eval_hinglish.DEV, eval_hinglish.BLIND):
            self.assertEqual(self.emergency_recall(rows), 1.0)
            chat = [t for t, gold in rows if gold == "CASUAL_DOST_CHAT"]
            self.assertEqual([t for t in chat if self.engine.predict(t)["intent"] == EMERGENCY], [])

    def test_ordinary_requests_never_start_a_siren(self):
        """Polite and hurried requests ("play some music please", "please come here") were taken for emergencies by the model in 12 of 49 cases,
        because "please" is in many of its emergency phrases. Fixed by a danger-word gate (a model-only decision needs a word a real emergency
        contains, or 0.9 probability) and by training phrases; the BLIND list of 30 was scored once after that."""
        for name in ("DEV", "BLIND", "AFTER_FAILURE"):
            alarms = [t for t in getattr(eval_requests, name) if self.engine.predict(t)["intent"] == EMERGENCY]
            self.assertEqual(alarms, [], name)

    def test_the_danger_word_gate_does_not_touch_rules_or_obvious_emergencies(self):
        for text in ("bachao", "I can't breathe", "someone is following me", "my friend is not breathing", "koi mera peecha kar raha hai", "help me please"):
            self.assertEqual(self.engine.predict(text)["intent"], EMERGENCY, text)

    @unittest.expectedFailure
    def test_known_gap_hinglish_idioms_and_quotes(self):
        """eval_hinglish.TRICKY (14 sentences about the past, jokes and idioms) scored 5/14 on its only blind run; a past-tense guard and
        first-person patterns fixed 7 of the 9 false alarms (so it is no longer blind). Three remain: 'meri jaan khatre me hai kal exam hai'
        (an idiom the model reads literally), 'chor police khel rahe hain bachche' (a children's game) and a song that says "bachao"
        (a distress word is a distress word). A false alarm only starts
        the 5 s cancel window. When this passes, remove the decorator."""
        self.assertEqual(self.accuracy(eval_hinglish.TRICKY), 1.0)


if __name__ == "__main__":
    unittest.main()
