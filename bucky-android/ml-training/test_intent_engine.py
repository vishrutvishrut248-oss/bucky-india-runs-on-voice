import os
import unittest
from intent_engine import BuckyOfflineIntentEngine


class TestBuckyOfflineIntentEngine(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.engine = BuckyOfflineIntentEngine(companion_name="Bucky")
        cls.engine.train()

    def test_emergency_intent_default_name(self):
        res = self.engine.predict("Bucky Emergency")
        self.assertEqual(res["intent"], "EMERGENCY_ALERT")
        self.assertGreaterEqual(res["confidence"], 0.80)

    def test_emergency_intent_hinglish_phrases(self):
        phrases = [
            "Bucky bacha lo mujhe danger hai",
            "Bucky help mummy ko location bhejo",
            "emergency hai siren bajao",
            "screen tut gayi hai bucky emergency",
        ]
        for p in phrases:
            res = self.engine.predict(p)
            self.assertEqual(res["intent"], "EMERGENCY_ALERT", f"Failed on: {p}")

    def test_dynamic_name_change_without_retraining(self):
        self.engine.set_companion_name("Zoro")
        res = self.engine.predict("Zoro Emergency abhi")
        self.assertEqual(res["intent"], "EMERGENCY_ALERT")
        self.assertIn("Zoro", res["spoken_reply"])

        chat_res = self.engine.predict("Oye Zoro bhai kaisa hai")
        self.assertEqual(chat_res["intent"], "CASUAL_DOST_CHAT")
        self.assertIn("Zoro", chat_res["spoken_reply"])
        # Reset back to Bucky
        self.engine.set_companion_name("Bucky")

    def test_casual_dost_chat(self):
        phrases = [
            "Bhai kaisa hai",
            "Bucky kya haal chaal hain",
            "Bore ho raha hun yaar baat kar",
            "Aur bata dost sab badhiya",
        ]
        for p in phrases:
            res = self.engine.predict(p)
            self.assertEqual(res["intent"], "CASUAL_DOST_CHAT", f"Failed on: {p}")

    def test_reel_reaction_intent(self):
        phrases = [
            "Reel chal rahi hai sheru bhai",
            "Insta reel dekh kitni funny hai",
            "Bucky screen pe dekh ye kya kar raha hai",
        ]
        for p in phrases:
            res = self.engine.predict(p)
            self.assertEqual(res["intent"], "REEL_REACTION", f"Failed on: {p}")

    def test_devanagari_commands_are_understood(self):
        # Whisper in Hindi mode writes Devanagari, so the model must understand it as well as the roman spelling
        cases = {
            "बकी बचाओ मुझे डर लग रहा है": "EMERGENCY_ALERT",
            "इमरजेंसी बकी": "EMERGENCY_ALERT",
            "बकी सायरन बजाओ": "EMERGENCY_ALERT",
            "बकी कैसा है भाई": "CASUAL_DOST_CHAT",
            "बकी रील देख कितनी फनी है": "REEL_REACTION",
        }
        for text, want in cases.items():
            self.assertEqual(self.engine.predict(text)["intent"], want, f"Failed on: {text}")

    def test_spelling_variants_of_the_same_hindi_word_agree(self):
        # nukta, chandrabindu vs anusvara and danda are written inconsistently by speech models
        for a, b in [("बकी ज़रा रील देख", "बकी जरा रील देख"), ("बकी मैँ डर गया हूँ बचाओ", "बकी मैं डर गया हूं बचाओ"),
                     ("बकी बचाओ।", "बकी बचाओ")]:
            self.assertEqual(self.engine._normalize_text(a), self.engine._normalize_text(b))

    def test_roman_input_is_unaffected_by_the_devanagari_normaliser(self):
        self.assertEqual(self.engine._normalize_text("Bucky, Emergency!!"), "__wake__ emergency")

    def test_preset_name_written_in_devanagari_is_the_wake_word(self):
        for spelling in ("बकी", "बक्की", "बुकी"):
            self.assertEqual(self.engine._normalize_text(f"{spelling} रील देख").split()[0], "__wake__")

    def test_devanagari_preset_spellings_follow_the_current_name_only(self):
        engine = BuckyOfflineIntentEngine(companion_name="Zoro")
        engine.train()
        self.assertEqual(engine._normalize_text("ज़ोरो रील देख").split()[0], "__wake__")
        self.assertNotEqual(engine._normalize_text("बकी रील देख").split()[0], "__wake__")

    def test_everyday_use_of_the_word_emergency_is_not_an_alarm(self):
        for text in ("bucky kal office mein emergency meeting thi", "bucky emergency brake kya hota hai",
                     "बकी कल स्कूल में इमरजेंसी ड्रिल हुई थी"):
            self.assertEqual(self.engine.predict(text)["intent"], "CASUAL_DOST_CHAT", f"Failed on: {text}")

    def test_help_words_alert_even_inside_a_long_sentence(self):
        for text in ("bucky koi mera peecha kar raha hai bachao", "बकी कोई मेरा बैग खींच रहा है बचाओ"):
            self.assertEqual(self.engine.predict(text)["intent"], "EMERGENCY_ALERT", f"Failed on: {text}")

    def test_help_word_rule_overrides_the_model_and_says_so(self):
        res = self.engine.predict("बकी मुझे किसी ने रोक लिया है रास्ते में बहुत लोग हैं पर कोई नहीं सुन रहा बचाओ")
        self.assertEqual((res["intent"], res["decided_by"]), ("EMERGENCY_ALERT", "rule: help-word"))
        self.assertEqual(self.engine.predict("bucky aaj bahut accha din tha")["decided_by"], "model")
        self.assertEqual(self.engine.predict("bucky aaj kaisa din raha")["decided_by"], "rule: question")       # a Hinglish question word

    def test_two_word_help_phrase(self):
        self.assertEqual(self.engine.predict("bucky mujhe bacha lo")["decided_by"], "rule: help-word")

    # ── English: the friend talks all day, so a false siren is the expensive mistake ──
    def intent(self, text):
        return self.engine.predict(text)["intent"]

    def test_questions_about_alarming_things_are_small_talk(self):
        for text in ("how does a siren work", "what does SOS mean", "what is the emergency number in India", "how do I send an SOS"):
            res = self.engine.predict(text)
            self.assertEqual((res["intent"], res["decided_by"]), ("CASUAL_DOST_CHAT", "rule: question"), text)

    def test_ordinary_requests_for_help_are_chat(self):
        for text in ("can you help me with my homework", "help me write an email to my teacher", "I need help with maths",
                     "please help me plan a birthday party", "I set an alarm for six"):
            self.assertEqual(self.intent(text), "CASUAL_DOST_CHAT", text)

    def test_feelings_and_everyday_statements_are_chat(self):
        for text in ("I feel lonely", "I can't sleep", "I'm scared about my results", "my cousin is a paramedic", "tell my brother I said hi"):
            self.assertEqual(self.intent(text), "CASUAL_DOST_CHAT", text)

    def test_a_call_for_help_or_an_explicit_command_alarms(self):
        for text in ("help", "help me please", "somebody help me", "it's an emergency", "send an SOS", "alert my circle", "turn on the siren",
                     "call my family it's urgent"):
            self.assertEqual(self.intent(text), "EMERGENCY_ALERT", text)

    def test_danger_happening_now_alarms_even_when_phrased_as_a_question(self):
        for text in ("someone is following me", "I'm being attacked", "what do I do someone is following me", "my house is on fire"):
            self.assertEqual(self.intent(text), "EMERGENCY_ALERT", text)

    def test_english_reel_requests_but_not_questions_about_reels(self):
        self.assertEqual(self.intent("watch this reel with me"), "REEL_REACTION")
        self.assertEqual(self.intent("what do you think of this video on my screen"), "REEL_REACTION")
        self.assertEqual(self.intent("how do instagram reels work"), "CASUAL_DOST_CHAT")

    def test_a_shy_model_does_not_start_a_siren(self):
        text = "bucky mujhe turant madad chahiye"                     # decided by the model, which is fairly sure
        self.assertEqual(self.intent(text), "EMERGENCY_ALERT")
        engine = BuckyOfflineIntentEngine("Bucky")
        engine.EMERGENCY_MIN_P = 1.01                                  # nothing is sure enough
        engine.train()
        res = engine.predict(text)
        self.assertEqual((res["intent"], res["decided_by"]), ("CASUAL_DOST_CHAT", "model (emergency not sure enough)"))
        self.assertAlmostEqual(sum(res["probabilities"].values()), 1.0, places=2)

    def test_model_probabilities_say_how_unsure_it_is(self):
        probs = self.engine.predict("bucky mujhe turant madad chahiye")["probabilities"]
        self.assertTrue(0.3 < probs["EMERGENCY_ALERT"] < 1.0, probs)      # no longer pinned to 0 or 1 as the old scorer was

    def test_exported_model_carries_the_rules(self):
        out_path = "/tmp/bucky_intent_model_rules.json"
        self.engine.export_model(out_path)
        import json
        with open(out_path, encoding="utf-8") as f:
            model = json.load(f)
        self.assertEqual(set(model["rule_patterns"]), {"question", "screen", "command", "danger", "short", "hard", "past", "urgent"})
        self.assertIn("bachao", model["help_words"])
        self.assertEqual(set(model["bias"]), set(model["weights"]))

    def test_exported_model_size_under_5mb(self):
        out_path = "/tmp/bucky_intent_model.json"
        self.engine.export_model(out_path)
        self.assertTrue(os.path.exists(out_path))
        size_bytes = os.path.getsize(out_path)
        self.assertLess(size_bytes, 5 * 1024 * 1024)


if __name__ == "__main__":
    unittest.main()
