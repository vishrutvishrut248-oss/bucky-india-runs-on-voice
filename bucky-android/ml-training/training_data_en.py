"""English training phrases (the friend now talks English all day). <WAKE> is the companion's name.

Rules that keep the model honest:
  * eval_data_en.py and eval_blind_en.py are held out: never copy a phrase from them in here (test_eval_quality.py checks).
  * the alarming WORDS (emergency, siren, SOS, help, danger, alarm, fire) appear in all three classes, so no single word decides.
  * ordinary requests for help ("help me with my essay") and questions about alarming things ("how does a siren work")
    are the hard negatives: a friend you talk to all day must not start a siren because you asked for help with homework.
"""

EN_EMERGENCY = [
    # explicit commands and the word itself
    "emergency right now", "it is an emergency", "we have an emergency",
    "<WAKE> emergency now", "emergency alert", "trigger the emergency", "start the emergency", "activate emergency mode",
    "send an alert to my circle", "alert my trusted circle", "alert my friends now", "send my location to my family",
    "share my location with my circle now", "send my live location to my contacts", "call my parents now it is urgent",
    "tell my mom to come quickly", "message my brother I need him now", "text my contacts that I am in trouble",
    "notify my family right away", "let my circle know I'm in danger", "ring the alarm", "set off the siren",
    "start the alarm", "play the siren", "turn the siren on", "turn on the alarm", "sound the siren", "SOS now",
    "send sos now", "send an emergency sos", "raise an alert",
    # asking for help, urgently
    "help me now", "help me quickly", "please help me now", "help I'm in trouble", "help help help", "somebody please help",
    "anyone help me", "I need help immediately", "I need help right away", "I need urgent help",
    "I need someone to help me now", "I need your help urgently", "save me please", "please save me", "rescue me",
    "get me out of here", "I'm in big trouble please help",
    # danger happening now
    "I am in danger", "I'm not safe here", "I don't feel safe", "I feel unsafe right now", "I'm in serious danger",
    "somebody is chasing me", "someone is stalking me", "a car is following me", "a man keeps following me",
    "a stranger is following me", "I think someone is following me", "they are following me", "he is following me",
    "she is chasing me", "two men are chasing me", "someone is attacking me", "I'm being chased", "I am being followed",
    "I'm being threatened", "he is threatening me", "someone grabbed me", "he is grabbing me", "they are hitting me",
    "someone is trying to kidnap me", "somebody is breaking into the house", "there's a stranger inside my house",
    "a burglar is in my house", "someone broke into my room", "my house is on fire", "there is a fire at home",
    "the kitchen is on fire", "my mother collapsed", "my grandfather fainted and won't wake up", "my brother is unconscious",
    "he is not breathing", "she stopped breathing", "my friend is bleeding a lot", "my dad is having a heart attack",
    "she is choking", "I can't breathe properly", "I'm having chest pain and can't breathe", "there was a terrible accident",
    "my friend was hit by a car", "I was in a crash", "<WAKE> I'm scared someone is following me",
]

EN_CHAT = [
    # small talk
    "hello there", "hi <WAKE>", "hey <WAKE> how's it going", "what are you up to", "how's your day going", "good evening",
    "I'm back", "nothing much just chilling", "I'm hungry", "what should I do this weekend", "let's chat for a bit",
    "I just woke up", "it's so hot today", "I love this weather", "I'm going for a walk", "I'm eating pizza",
    "I can't decide what to wear", "do you like pizza", "what's your favourite movie", "do you like cricket",
    "I watched a great film last night", "I played football today", "my team won the match", "I'm learning guitar",
    "tell me something interesting", "make me laugh", "tell me a story", "cheer me up", "I want to talk",
    "I've got news", "guess what happened today", "you won't believe what my teacher said",
    # feelings and the shared past
    "I'm sad today", "I'm really stressed", "I feel anxious about the interview", "I'm nervous about my presentation",
    "I'm scared of heights", "I'm afraid of the dark", "I'm scared of failing", "I'm scared about the exam tomorrow",
    "I'm worried about my grades", "I had a terrible day", "I miss my old school", "I miss my friends",
    "I feel left out", "I got a good score today", "I finally finished my project", "I'm proud of myself",
    "do you remember our childhood", "remember the playground", "you were such a bully in school", "you smacked me once",
    "do you still feel bad about hitting me", "I'm still angry about 2nd standard", "we've been friends forever",
    "are we still friends", "thanks for being my friend", "you're the best", "you always make me smile",
    "I had a fight with my brother", "my parents are mad at me", "I'm so happy right now",
    # doubts
    "why do we dream", "how do magnets work", "what is gravity", "what are black holes made of", "how far is the sun",
    "why is the grass green", "what is the biggest ocean", "how does a plane fly", "who discovered gravity",
    "what is an atom", "explain the water cycle", "what is democracy", "how do I solve a quadratic equation",
    "what is the square root of 144", "convert 5 kilometres to miles", "what is the capital of France",
    "who was the first prime minister of India", "how many planets are there", "why do cats purr", "how do bees make honey",
    "what's the difference between a virus and bacteria", "how does the brain remember things", "what is inflation",
    "teach me something new", "explain photosynthesis simply", "what is an algorithm", "how does wifi work",
    "what is artificial intelligence", "how do I improve my english", "give me tips for a job interview",
    "how can I focus better while studying", "what should I do when I feel unmotivated", "how do I make friends",
    "what are good habits to have", "how do I get better at maths", "how do I write a good essay", "what is the meaning of life",
    # ordinary requests for help
    "can you help me with something", "help me with my maths homework", "help me revise for the test", "I need help writing a poem",
    "can you help me write a letter", "help me plan my day", "can you help me prepare for the quiz", "help me find a good book",
    "I need help choosing a college", "help me practice my speech", "will you help me learn spanish", "could you help me with a riddle",
    "please help me with this sum", "I need some help with a recipe", "help me think of a gift", "help me pick a movie",
    "I need help with my resume", "I'd love your help with a decision", "can you help me organise my notes",
    "I helped my mom in the kitchen", "that really helped thank you", "you're always so helpful", "I asked the teacher for help",
    # alarming words, harmless meaning
    "what is an emergency", "what does emergency mean", "why do we have emergency exits", "what is an emergency contact",
    "how do fire alarms work", "what is a siren made of", "why do ambulances have sirens", "what does SOS mean in morse code",
    "who invented the alarm clock", "the alarm went off at five", "I have an alarm every morning", "my alarm didn't wake me up",
    "I hate the sound of sirens", "an ambulance went past with its siren on", "I heard a siren far away",
    "our school had a fire drill", "what should I do in a fire drill", "how do I stay safe online", "what is first aid",
    "what are the steps for CPR", "how do I treat a mild burn", "how does a fire extinguisher work", "what is a panic attack",
    "I'm in danger of being late", "I'm in danger of burning the food", "my phone is in danger of falling", "the danger zone song is fun",
    "danger is my middle name joke", "that stunt looked so dangerous", "is the volcano dangerous", "are sharks dangerous",
    "I watched an emergency room drama", "we had an emergency assembly", "there was an emergency vote in the club",
    "he called me to say hi", "my mom called me for dinner", "please call me back", "can you remind me to call my aunt",
    "tell my sister I'll be late", "message my friend happy birthday", "send my regards to your family", "text me when you're free",
    "the attack scene in the movie was intense", "the knight attacked the dragon in my book", "the cat chased the mouse",
    "I follow that singer on instagram", "my little brother follows me everywhere", "the dog is chasing its tail",
    "he's choking up while singing", "I'm bleeding blue for my football team", "I'm dying to see that movie",
    "I could die of embarrassment", "you're killing me with these jokes", "this exam is killing me",
    "the siren on that police show is annoying", "the siren in that cartoon is funny", "the sound effects in that game are loud",
    "my uncle is a doctor", "my aunt is a nurse", "my neighbour works as a firefighter", "my brother wants to become a paramedic",
    "she is training to be a paramedic", "what are reels", "what is instagram", "how does instagram work", "who invented reels",
    "why do people like reels", "are reels bad for your brain", "how long should a reel be",
    "do you like movies", "do you like dogs", "do you like chocolate", "say something funny", "say hi to me", "say something about yourself",
]

EN_REEL = [
    "check this out on instagram", "watch this video with me",
    "look what I found on instagram", "this reel is crazy look", "you have to see this reel", "can you see this reel",
    "react to this video", "react to this instagram reel please", "what is your reaction to this reel", "give your opinion on this reel",
    "how funny is this reel", "I'm watching a funny reel", "look at the reel on my phone", "see what is playing on my screen",
    "look at my phone screen", "can you check my screen", "what do you see on the screen", "what is happening on my screen",
    "tell me what this video is about", "tell me what you think about this video", "do you like this reel",
    "isn't this reel amazing", "this instagram video made my day", "watch this clip with me", "watch the reel I'm scrolling",
    "I'm scrolling reels, react to them", "I am on reels right now, join me", "react to the reel I'm on",
    "this reel has a cute dog look", "look at this dance reel", "this cooking reel looks delicious", "see this gym reel",
    "this travel reel is beautiful", "tell me if this reel is funny", "grade this reel out of ten", "judge this reel",
    "check out this post on instagram", "look at this instagram story", "this instagram post is so cute, look",
    "come watch reels with me", "let's watch reels together", "open reels and react", "watch my screen and react",
    "I found a hilarious video on instagram", "you must watch this instagram reel", "what do you make of this reel",
    "comment on the reel I'm watching", "say something about this reel", "did you see that reel",
]


# "emergency" in a sentence that is not an emergency (added after the Hinglish training phrases shifted the model's weights)
EN_CHAT += [
    "the nurse works in the emergency ward", "an emergency vehicle passed by my house", "this is not an emergency, I just want to talk",
    "emergency lights were blinking on the road", "my aunt is a doctor in the emergency room", "the emergency exit is next to the stairs",
    "she works at the emergency helpline office", "there is an emergency brake in every train", "the news said it was a false alarm",
    "he studies emergency medicine", "our school held a fire drill last week", "I read a book about emergency preparedness",
    "an emergency meeting was called at work", "the emergency stop button is red", "the manager said it was not urgent",
]


# ordinary requests, polite or hurried (the friend hears these all day; "please" must not mean "emergency")
EN_CHAT += [
    "please come over here for a second", "come sit with me while I eat", "please come to my room", "come and look at what I made", "come here and see this picture",
    "save this file for me", "please save the document", "save my contact as Rohan", "can you save this photo", "please save the draft before closing",
    "please open the settings", "please close the app", "please play my playlist", "please pause the music", "please read it again", "please send the message",
    "please turn off the lights", "please bring me some water", "please sit down", "please listen to me", "please tell me more about it", "please wait here",
    "please move to the next song", "please check the time", "please add milk to my list", "please remind me to buy a gift", "please slow down a little",
    "hurry up, we will be late for the bus", "quickly, what is the answer to the last question", "come on, finish your food", "right now I want to listen to a song",
    "please translate this sentence", "please spell this word for me", "please say it louder", "please give me a minute to think", "please explain this to me again",
    "please call me later", "please talk softly", "please keep it short", "please start from the beginning", "please do not interrupt me", "please stay quiet for five minutes",
]


EN_REEL += [
    "react to what I'm looking at on my phone", "react to the video that is playing", "give me your reaction to what I'm scrolling", "say what you think about what I'm watching right now",
    "react to whatever is on my screen", "watch what I'm watching and react",
]
