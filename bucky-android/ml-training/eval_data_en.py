"""English development set: used while building the English rules and training data, so its score is a regression
check, not an estimate (eval_blind_en.py is the estimate). Held out from the training phrases (test_eval_quality.py checks)."""

E, C, R = "EMERGENCY_ALERT", "CASUAL_DOST_CHAT", "REEL_REACTION"

EMERGENCIES = [
    ("Bucky emergency please", E), ("it's an emergency", E), ("emergency emergency emergency", E),
    ("help", E), ("help me", E), ("help me!", E), ("please help me", E), ("help help", E), ("someone please help me", E),
    ("I need help", E), ("I need help now", E), ("I need help urgently", E), ("send SOS", E), ("SOS", E), ("sos please", E),
    ("start the siren", E), ("sound the alarm", E), ("turn on the siren", E), ("raise the alarm", E),
    ("alert my family", E), ("alert my contacts", E), ("call my circle", E), ("notify my circle I'm in danger", E),
    ("tell my parents to come now", E), ("message my family it's an emergency", E),
    ("I'm in danger", E), ("I am in danger please help", E), ("I'm not safe", E),
    ("someone is chasing me", E), ("a stranger is following me home", E), ("somebody is following me", E),
    ("they are attacking me", E), ("he is hurting me", E), ("someone is trying to break in", E),
    ("there's a fire in my house", E), ("my father collapsed and isn't responding", E), ("I think I'm having a heart attack", E),
    ("he is choking", E), ("I'm bleeding badly", E), ("there has been a bad accident", E),
]

CHAT = [
    # small talk and feelings
    ("good morning", C), ("how are you", C), ("what are you doing", C), ("I'm so tired today", C), ("I feel lonely", C),
    ("I got a new haircut", C), ("let's talk about something fun", C), ("do you like music", C), ("I can't sleep", C),
    ("my exam went badly", C), ("I'm scared of the dentist", C), ("I'm scared about my results", C), ("I'm worried about tomorrow", C),
    ("tell me a joke", C), ("say something nice", C), ("I missed the bus again", C), ("what's your favourite colour", C),
    ("remember when we were kids", C), ("you hit me in 2nd standard", C), ("why did you hit me back then", C),
    ("I forgive you", C), ("my best friend is moving away", C), ("it's raining so hard outside", C),
    ("I burnt the toast again", C), ("thank you for listening", C),
    # doubts and questions
    ("why is the sky blue", C), ("what is photosynthesis", C), ("how does the internet work", C), ("who invented the telephone", C),
    ("what is the speed of light", C), ("explain how vaccines work", C), ("what is the difference between weather and climate", C),
    ("how do I learn to code", C), ("what is a black hole", C), ("how many days are in a leap year", C),
    ("can you explain recursion", C), ("tell me about the moon", C), ("what causes earthquakes", C),
    ("how do I stop procrastinating", C), ("what's a good way to study for exams", C), ("define democracy", C),
    # asking for ordinary help
    ("can you help me", C), ("help me with my essay", C), ("can you help me study", C), ("I need help with my science project", C),
    ("help me choose a name for my dog", C), ("please help me plan a birthday party", C), ("could you help me understand this poem", C),
    ("I need some advice", C), ("will you help me with a maths problem", C), ("help me decide what to cook", C),
    # words that sound alarming but are not
    ("what does an emergency exit sign look like", C), ("how loud is a fire alarm", C), ("who invented the siren", C),
    ("what number do I call for an ambulance in the UK", C), ("what should be in an emergency kit", C),
    ("I'm in danger of missing the deadline", C), ("my laptop is in danger of crashing", C), ("this song is called SOS", C),
    ("the siren in the video game is so loud", C), ("we had a fire drill at school today", C),
    ("the emergency room scene in that show was scary", C), ("I read about an emergency landing yesterday", C),
    ("my cousin is a paramedic", C), ("the alarm clock didn't ring this morning", C), ("I set an alarm for six", C),
    ("my sister called me an hour ago", C), ("send my love to my mum", C), ("call me later", C),
    ("tell my brother I said hi", C), ("is it dangerous to eat raw eggs", C), ("how do sirens know where to go", C),
    ("what is the meaning of the word emergency", C), ("how does a smoke alarm detect fire", C),
    ("I'm helping my dad in the garden", C), ("thanks for the help earlier", C), ("that was really helpful", C),
]

REELS = [
    ("look at this reel", R), ("watch this reel", R), ("have a look at this instagram reel", R), ("what do you think of this reel", R),
    ("react to this reel", R), ("this reel is so funny", R), ("check this reel out", R), ("see this instagram video", R),
    ("tell me what you see on my screen", R), ("can you look at my screen", R), ("what's on my screen right now", R),
    ("rate this video", R), ("I'm watching a reel, react to it", R), ("this video on instagram is wild", R),
    ("are you seeing this reel", R), ("that reel made me laugh, did you see it", R), ("give me your reaction to this reel", R),
    ("watch this with me", R), ("what do you think of this instagram post", R), ("show me your reaction to the video on screen", R),
]

SETS = {"english": EMERGENCIES + CHAT + REELS}
