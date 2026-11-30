"""Rules that run BEFORE the statistical intent model.

The friend now talks all day, so the cost of a false "emergency" is no longer a rare annoyance: asking "how does a siren work"
or "can you help me with my homework" must never start a siren. The rules encode three things the model cannot be trusted with:

  1. Hindi distress words (bachao ...) always alarm.
  2. A question ABOUT something (what / why / how / explain ...) is small talk, unless it also describes danger happening now.
  3. Explicit commands ("send an SOS", "alert my circle"), a bare "help" / "emergency", and danger happening now alarm.

Everything else goes to the model. Patterns run on the normalised text of the engine: lower case, punctuation turned into
spaces ("I'm" becomes "i m"), the companion's name removed. A JavaScript port (simulator/src/04-brain.js) serves the static mode;
simulator/tests/intent_rules_parity.cjs runs both on every evaluation sentence so they cannot drift."""
import re
from typing import Optional

EMERGENCY, CHAT, REEL = "EMERGENCY_ALERT", "CASUAL_DOST_CHAT", "REEL_REACTION"

# Hindi distress calls: unambiguous, and a false alarm only starts the cancel countdown.
HARD_WORDS = {"bachao", "bachalo", "बचाओ", "बचालो"}
HARD_PAIRS = {("bacha", "lo"), ("bacha", "le"), ("बचा", "लो"), ("बचा", "ले")}

_Q_ROMAN = ("kya|kyaa|kyun|kyu|kyon|kaise|kese|kaisa|kaisi|kab|kahan|kaha|kaun|kon|kitna|kitne|kitni|kis|kisne|kiska|kaunsa|konsa|kaunsi|konsi|"
            "samjhao|samjha do|samjhana")      # not "batao": "circle ko bata do" is a command
_Q_DEVA = "क्या|क्यों|क्यूं|कैसे|कैसा|कैसी|कब|कहां|कौन|कितना|कितने|कितनी|किस|किसने|किसका|कौनसा|कौनसी|समझाओ"
_FILLER_HI = r"(?:please|pls|plz|arre|are|oye|yaar|bhai|jaldi|abhi|koi|toh|to|zara|ab)"
_FILLER = r"(?:oh|please|pls|plz|now|quick|quickly|hey|just|it s|its|this is|an|a|very|big|somebody|someone|anyone|anybody)"

PATTERNS = {
    # "how does a siren work", "what does SOS mean", "explain gravity": a question about a topic
    "question": (r"^(?:(?:hey|hi|ok|okay|so|um|well|and|but|also|please|tell me|let me know|i wonder|i was wondering)\s+)*"
                 r"(?:what|whats|why|how|when|where|who|whom|whose|which|explain|define|describe|meaning of|difference between)\b"
                 # Hinglish and Hindi: a question word anywhere (the tokens are separated by single spaces)
                 rf"|^(?:.* )?(?:{_Q_ROMAN}|{_Q_DEVA})(?: .*)?$"),
    # a question that is also a request about the screen or a reel is not small talk about a topic
    "screen": (r"\b(?:reel|reels|insta|instagram|this video|my screen|the screen|on screen|this clip|watching)\b"
               r"|\bscreen (?:pe|par|me|mein)\b|\b(?:ye|yeh|is|iss|wo|woh|us) (?:video|clip|reel|post)\b|\bvideo dekh|(?:^| )(?:वीडियो|रील|इंस्टा|इंस्टाग्राम|स्क्रीन)(?: |$)"),
    # explicit commands
    "command": (r"\b(?:send|trigger|raise|sound|start|activate|set off|turn on|ring|play)\s+(?:an?\s+|the\s+|my\s+)?"
                r"(?:emergency\s+)?(?:sos|alert|alarm|siren|emergency)\b"
                r"|\bturn the (?:siren|alarm) on\b"
                r"|\b(?:alert|notify|warn)\s+(?:my\s+|the\s+)?(?:circle|trusted circle|emergency contacts|family|contacts|parents|friends)\b"
                r"|\bcall\s+(?:my\s+|the\s+)?(?:circle|trusted circle|emergency contacts)\b"
                r"|\b(?:call|text|message|tell|inform|ping)\s+my\s+(?:circle|family|contacts|parents|mom|mum|mummy|dad|papa|brother|sister|trusted circle)\b"
                r".*\b(?:urgent|urgently|emergency|danger|trouble|come (?:now|quickly|here|fast|immediately|right away))\b"
                r"|\b(?:siren|alarm)\s+(?:baja|bajao|chalu|chalao|on)\b|\bsos\s+(?:bhejo|bhej do|alert)\b"
                # Hinglish: "sos bhejo", "siren bajao", "mummy ko alert karo", "police ko bulao"
                r"|\b(?:sos|alert|siren)(?: [a-z]+){0,2} (?:bhejo|bhej do|bhej de|bajao|baja do|baja de|chalu karo|chalu kar do|karo|kar do)\b"
                r"|\bko (?:ek )?(?:alert|sos|emergency)(?: [a-z]+){0,2}\b"
                r"|\b(?:police|pulis|ambulance|fire brigade)(?: ko)? (?:bulao|bula do|bula lo|bulalo|call karo|call kar do)\b"
                r"|(?:^| )(?:एसओएस|सायरन)(?: [ऀ-ॿ]+){0,2} (?:भेजो|भेज दो|बजाओ|बजा दो|चालू करो|चालू कर दो)(?: |$)"),
    # danger happening now
    "danger": (r"\b(?:following|chasing|stalking|attacking|threatening|kidnapping|grabbing|hurting|hitting|robbing|mugging|harassing)\s+(?:me|us)\b"
               r"|\bi(?: m| am)\s+being\s+(?:chased|followed|attacked|threatened|robbed|mugged|harassed|stalked|kidnapped)\b"
               r"|\b(?:breaking|broke|break)\s+in(?:to)?\b|\b(?:burglar|intruder)\b|\bstranger\s+(?:inside|in)\s+my\s+(?:house|home|room)\b"
               r"|\bi(?: m| am)\s+in\s+(?:serious\s+|real\s+|big\s+|great\s+)?danger\b(?!\s+of)|\bi(?: m| am)\s+(?:not safe|unsafe)\b"
               r"|\bi\s+(?:don t|do not)\s+feel\s+safe\b|\bi\s+feel\s+unsafe\b|\bnot safe here\b"
               r"|\bnot breathing\b|\b(?:stopped|stops)\s+breathing\b|\bcan t breathe\b|\bcannot breathe\b"
               r"|\b(?:having|has|got)\s+(?:a\s+)?heart attack\b"
               r"|\b(?:house|home|kitchen|building|flat|room|car|apartment)\s+(?:is\s+)?on fire\b|\bthere (?:s|is) a fire (?:in|at)\b"
               r"|\bmy\s+(?:mother|mom|mum|father|dad|brother|sister|friend|grandfather|grandmother|grandma|grandpa|husband|wife|son|daughter|baby)\s+"
               r"(?:is\s+|has\s+|just\s+)?(?:collapsed|fainted|unconscious|unresponsive)\b"
               r"|\b(?:he|she)\s+(?:is\s+|s\s+)choking\b(?!\s+up)|\bis choking\b(?!\s+up)"
               r"|\b(?:terrible|bad|serious|horrible)\s+accident\b|\bhit by a (?:car|bus|truck|bike)\b|\bin a (?:car )?crash\b"
               r"|\bbleeding (?:a lot|badly|heavily)\b|\blosing a lot of blood\b"
               # Hinglish: someone following / hitting / threatening me, a break-in, fire, cannot breathe, fainted, heart attack, accident, not safe
               r"|\bpee?chh?a kar (?:raha|rahi|rahe)\b|\bpeeche pad(?:a|e|i)? (?:hai|hain|gaya|gaye)\b|\b(?:follow|chase) kar (?:raha|rahi|rahe)\b|\bmere peeche (?:koi|ek)\b"
               r"|\b(?:koi |log )?mujhe (?:koi )?(?:maar (?:raha|rahi|rahe|dega|denge)|maarne|kidnap|dhamki|utha (?:ke|kar) le)\b|\bkidnap kar (?:raha|rahi|rahe)\b"
               r"|\b(?:chor|daku|dacoit|goonde|badmash)(?: [a-z]+){0,2} (?:ghus|ghuse|aa gaya|aaya)\b|\bghar me chor\b|\bdarwaza tod (?:raha|rahe|rahi)\b"
               r"|\baag lag (?:gayi|gai|gaya|rahi)\b|\baag lagi hai\b"
               r"|\bsaans nahi (?:aa|le|le pa) (?:rahi|raha|rahe|pa raha|pa rahi)\b|\bbehosh (?:ho (?:gaya|gayi|gaye)|hai)\b|\bheart attack (?:aa|aaya|aayi|hua)\b|\bdil ka daura\b"
               r"|\baccident ho (?:gaya|gayi)\b|\bbahut khoon\b|\bkhoon (?:beh|nikal)\b"
               r"|\b(?:danger|khatre) (?:me|mein|mai) (?:hoon|hun|hu|hain)\b|\b(?:main|mai|hum|ham) khatre me\b|\b(?:mujhe|hamein|humein) (?:yaha |yahan |yaha pe )?safe nahi\b|\b(?:main|mai|hum) (?:yaha |yahan )?safe nahi\b|\bsurakshit nahi\b"
               r"|(?:^| )पीछा कर रह(?:ा|ी|े)(?: |$)|आग लग (?:गई|गयी|गया|रही)|सांस नहीं (?:आ|ले)|बेहोश (?:हो|है)|खतरे में|चोर (?:घुस|आ)"),
    # the whole utterance is a call for help
    "short": (rf"^(?:{_FILLER}\s+)*(?:emergency|sos|help(?:\s+me|\s+us)?|save\s+me|rescue\s+me)(?:\s+(?:please|pls|plz|now|quickly|emergency|help|me|sos|right now))*$"
              # Hinglish: "madad karo", "help karo jaldi", "emergency hai"
              rf"|^(?:{_FILLER_HI}\s+)*(?:madad|(?:madad|help) (?:karo|kar do|kijiye|chahiye)|emergency (?:hai|ho gayi|ho gaya|h)|मदद(?: करो| कर दो| कीजिए| चाहिए)?|इमरजेंसी है)"
              rf"(?:\s+(?:please|pls|plz|jaldi|abhi|yaar|bhai|turant|mujhe|ab))*$"
              r"|^i need (?:urgent |immediate )?help(?: (?:now|right now|right away|immediately|urgently|quickly))+$|^i need urgent help$"),
}
# "bachaooo", "bachaoo": the distress call with stretched vowels (every spelling of the exact word is in HARD_WORDS)
PATTERNS["hard"] = r"(?:^| )(?:ba+c+h+a+o+|bacha+lo+)(?: |$)"
# "the fire was last year": a Hinglish past-tense marker (tha / thi / the) without any urgency word means a story, not a call for help
PATTERNS["past"] = r"(?:^| )(?:tha|thi|the)(?: |$)"
PATTERNS["urgent"] = r"(?:^| )(?:abhi|jaldi|turant|please|pls|plz|now|quickly|urgent|fauran)(?: |$)"
_RE = {name: re.compile(p) for name, p in PATTERNS.items()}


# Words that real emergencies contain. A decision made by the MODEL alone (no rule) must either contain one of these or be very sure:
# "please open the app" and "play some music please" were taken for emergencies by the model (12 of 49 polite requests in a check), because
# the word "please" is in many of its emergency phrases. Substrings, so that "bachaooo", "chasing", "behosh" all count.
DANGER_STEMS = (
    "help", "save", "rescue", "emergenc", "sos", "danger", "unsafe", "attack", "chas", "follow", "stalk", "kidnap", "abduct", "thie", "robb", "burglar", "intrud",
    "break in", "broke in", "knife", "gun", "weapon", "fire", "burn", "smoke", "bleed", "blood", "breath", "chok", "faint", "unconscious", "collaps", "heart", "accident",
    "crash", "ambulance", "police", "hurt", "beat", "hit", "threat", "harass", "molest", "assault", "drown", "trapped", "poison", "overdose", "suicid", "dying", "dead", "kill",
    "bachao", "bacha", "madad", "khatr", "chor", "aag", "khoon", "behosh", "saans", "maar", "hamla", "dhamki", "pareshan", "chhed", "peecha", "pichha", "peeche", "band kar", "doob",
    "zeher", "jaan", "marne", "mar jaa", "gir gay", "girgay", "ghus", "tod",
    "बचा", "मदद", "खतर", "चोर", "आग", "खून", "बेहोश", "सांस", "मार", "हमला", "पुलिस", "एम्बुलेंस", "धमकी", "पीछा", "इमरजेंसी", "डूब", "ज़हर", "जहर", "जान", "घुस", "तोड़", "तोड",
)


def has_danger_word(text: str) -> bool:
    return any(stem in text for stem in DANGER_STEMS)


def hard_word(words) -> bool:
    return any(w in HARD_WORDS for w in words) or any(pair in HARD_PAIRS for pair in zip(words, words[1:]))


def rule_intent(words) -> Optional[tuple]:
    """(intent, rule name) or None when the model should decide. `words` = normalised tokens."""
    spoken = [w for w in words if w != "__wake__"]
    text = " ".join(spoken)
    if hard_word(spoken) or _RE["hard"].search(text):
        return EMERGENCY, "help-word"
    danger = _RE["danger"].search(text)
    if danger and _RE["past"].search(text) and not _RE["urgent"].search(text):
        danger = None                                               # a story about the past, nothing is happening now
    if _RE["question"].match(text) and not danger and not _RE["screen"].search(text):
        return CHAT, "question"
    if _RE["command"].search(text):
        return EMERGENCY, "command"
    if danger:
        return EMERGENCY, "danger"
    if len(spoken) <= 7 and _RE["short"].match(text):
        return EMERGENCY, "short-call"
    return None
