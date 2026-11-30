"""English blind test set: written BEFORE the English training data and the English rules existed, and not run until the
engine was final. Score it once per model version (evaluate.py --blind); if you tune against it, write a new one.
Hand-written by one author, so it is still not real speech from real people.

The point of this set is the thing the friend app now does all day: free English conversation and doubts.
Anything that merely MENTIONS emergency words (a question about sirens, "help me with my homework") must stay chat."""

E, C, R = "EMERGENCY_ALERT", "CASUAL_DOST_CHAT", "REEL_REACTION"

EMERGENCIES = [
    ("this is an emergency", E), ("help me please", E), ("please help", E), ("somebody help me", E),
    ("save me", E), ("I need help right now", E), ("send an SOS", E), ("alert my circle", E), ("call my family it's urgent", E),
    ("someone is following me", E), ("I'm being attacked", E), ("a man is chasing me", E), ("someone is breaking into my house", E),
    ("my friend is not breathing", E), ("I can't breathe", E), ("emergency emergency", E), ("Bucky I'm in danger", E),
    ("trigger the alarm", E), ("text my parents that I'm in trouble", E),
]

CHAT = [
    ("hey what's up", C), ("I'm bored", C), ("tell me something funny", C), ("I had a great day today", C),
    ("I'm so nervous about tomorrow", C), ("my phone is about to die", C), ("what should I watch tonight", C),
    ("do you remember our school", C),
    ("why is the ocean salty", C), ("how do airplanes stay in the air", C), ("what is the capital of Japan", C),
    ("explain gravity to me like I'm ten", C), ("what does SOS stand for", C), ("how does a siren work", C),
    ("what is the emergency number in India", C), ("can you help me with my homework", C), ("I need help with maths", C),
    ("help me write an email to my teacher", C), ("what is an emergency brake", C), ("help me understand fractions", C),
    ("can you help me pick a gift", C),
    ("I'm in danger of failing physics", C), ("my phone battery is in danger", C), ("the movie had an emergency landing scene", C),
    ("there was an emergency meeting at school today", C), ("the siren in that song is so annoying", C),
    ("danger mouse is a funny cartoon", C), ("I watched a documentary about fire safety", C),
    ("what is a reel", C), ("how do instagram reels work", C),
]

REELS = [
    ("watch this reel with me", R), ("look at this reel", R), ("check out this instagram reel", R),
    ("what do you think of this video on my screen", R), ("react to this reel", R), ("this reel is hilarious look", R),
    ("can you see my screen", R), ("tell me what is on my screen", R), ("rate this reel", R), ("are you watching this reel", R),
    ("that instagram video is crazy see it", R), ("react to what I'm watching", R),
]

# second tricky set (sentences that merely mention emergency words), written after the first one was used up
TRICKY2 = [
    ("my dad works in the emergency department", C), ("an emergency fund is a good idea right", C),
    ("the emergency broadcast test beeped on the tv", C), ("there is an emergency stop button on the treadmill", C),
    ("the doctor said it was not an emergency", C), ("the emergency lights flickered in the cinema", C),
    ("yaar emergency fund kaise banate hain", C), ("bucky ye emergency wali movie kaisi hai", C),
    ("बकी इमरजेंसी लाइट कैसे काम करती है", C), ("आज अस्पताल के बाहर इमरजेंसी गाड़ी खड़ी थी", C),
]

SETS = {"english": EMERGENCIES + CHAT + REELS, "tricky2": TRICKY2}
