"""Generate a synthetic conversation dataset for teaching the tiny model to chat.

    python make_chat_data.py --name chat_v2          # writes datasets/chat_v2.txt (~2 MB)

Every conversation looks like this:

    User: hi
    Bot: Hello! How can I help you today?
    User: my name is Tavimo
    Bot: Nice to meet you, Tavimo!

Real chat models learn from millions of human-written conversations. A 0.8M-parameter
model can't absorb that, so this script builds a small, consistent "world" of topics
with lots of different phrasings.

It is built to teach COPYING, which a small model otherwise avoids:
  - most names are made-up words, so the model can't memorise a name list and has to
    copy whatever you typed;
  - colors and foods come from long lists, and "repeat after me" practices pure copying;
  - sums are always restated ("3 plus 4 is 7"), which puts both numbers right next to
    the answer, a tiny version of "showing your working".
"""
import argparse
import random

from paths import DATASETS

BOT = "Mini"
NAMES = ["Alex", "Sam", "Priya", "Rahul", "Maria", "John", "Aisha", "Wei", "Arjun", "Emma",
         "Ravi", "Sara", "Omar", "Neha", "Leo", "Anna", "Kiran", "Tom", "Meera", "Lucas"]
# Made-up names are glued together from these syllables. Capitals are limited to letters the
# model's vocabulary already has (it has no capital Q, V, X or Z), so fine-tuning keeps the vocab.
SYLLABLES = ["ka", "ri", "mo", "na", "li", "sa", "te", "ro", "mi", "ja", "de", "shi", "ra", "ko",
             "ni", "ya", "lu", "be", "ha", "pa", "so", "ga", "fe", "do", "re", "chi", "an", "el",
             "or", "is", "um", "ta", "vi", "zu", "ke", "no", "wa", "bi", "tu", "me", "jo", "ar", "in"]
# eval_chat.py tests on colors, foods and names that are NOT in these lists.
COLORS = ["red", "blue", "green", "yellow", "purple", "orange", "black", "white", "pink", "brown",
          "grey", "gold", "silver", "navy", "teal", "maroon", "violet", "indigo", "beige", "cyan",
          "lavender", "olive", "peach", "mint", "coral", "turquoise", "magenta", "crimson", "lilac",
          "amber", "ivory", "bronze", "ruby", "emerald", "sapphire", "charcoal", "cream", "rose",
          "sky blue", "lime"]
FOODS = ["pizza", "pasta", "biryani", "ice cream", "dosa", "burgers", "sushi", "noodles", "cake",
         "samosa", "idli", "chocolate", "mango", "paneer", "tacos", "pancakes", "momos", "pav bhaji",
         "fries", "salad", "soup", "sandwiches", "dumplings", "ramen", "curry", "paratha", "jalebi",
         "cookies", "apples", "bananas", "fried rice", "kebabs", "falafel", "waffles", "cheesecake",
         "brownies", "popcorn", "gulab jamun", "chole bhature", "vada pav"]
WORDS = ["hello", "world", "good", "morning", "apple", "happy", "sky", "music", "rain", "sun",
         "friend", "coffee", "tea", "book", "dream", "star", "moon", "river", "cat", "dog", "fast",
         "slow", "big", "small", "love", "code", "robot", "mini", "night", "smile", "cloud", "light"]

JOKES = [
    "Why did the computer go to the doctor? Because it had a virus!",
    "Why do programmers prefer dark mode? Because light attracts bugs!",
    "What do you call a bear with no teeth? A gummy bear!",
    "Why did the math book look sad? It had too many problems.",
    "Why can't a bicycle stand on its own? It is two tired!",
]
FACTS = [
    "The sun is a star.", "Water boils at 100 degrees Celsius.",
    "A week has seven days.", "Cats sleep for most of the day.",
    "The moon goes around the earth.", "Bees make honey.",
    "There are 24 hours in a day.", "Plants need sunlight to grow.",
]

KEEP_CASE = True   # third tuple item: don't change the case of this user message


def pick(*options):
    return random.choice(options)


def made_up_name():
    first = random.choice([s for s in SYLLABLES if s[0] not in "qvxz"])
    rest = "".join(random.choice(SYLLABLES) for _ in range(random.randint(1, 2)))
    return (first + rest).capitalize()


def casual(text, keep_case=False):
    """Randomly vary how the user types: case and punctuation."""
    if not keep_case:
        r = random.random()
        if r < 0.4:
            text = text.lower()
        elif r < 0.55:
            text = text[0].upper() + text[1:]
    if random.random() < 0.3:
        text = text.rstrip("?!.") + pick("?", "!", ".", "??")
    return text


# Each topic returns a list of (user, bot) or (user, bot, KEEP_CASE) turns.
def greeting(s):
    u = pick("hi", "hello", "hey", "hey there", "hi there", "good morning", "good evening", "yo",
             "hello bot", "hey mini", "hi mini", "namaste", "wassup", "sup", "hii")
    b = pick("Hello! How can I help you today?", "Hi there! What would you like to talk about?",
             "Hey! Nice to see you.", "Hello! How are you doing?")
    return [(u, b)]


def how_are_you(s):
    u = pick("how are you", "how are you doing", "how is it going", "how do you feel", "are you okay")
    b = pick("I'm doing great, thanks for asking! How about you?", "I'm good, thank you! How are you?",
             "I feel fine today. How are you?")
    if random.random() < 0.5:
        u2 = pick("i am good", "i'm fine", "great", "pretty good", "i am happy today", "not bad")
        b2 = pick("That's great to hear!", "Glad to hear that!", "Awesome! I'm happy for you.")
    else:
        u2 = pick("not good", "i am sad", "i feel tired", "bad day", "i am not feeling well")
        b2 = pick("I'm sorry to hear that. Do you want to talk about it?",
                  "That sounds hard. I hope things get better soon.",
                  "Sorry about that. Take some rest and be kind to yourself.")
    return [(u, b), (u2, b2)]


def bot_name(s):
    u = pick("what is your name", "what's your name", "who are you", "tell me your name", "do you have a name")
    b = pick(f"My name is {BOT}. I'm a tiny language model.", f"I'm {BOT}, a small chat bot.",
             f"I am {BOT}! Nice to meet you.")
    return [(u, b)]


def user_name(s):
    n = made_up_name() if random.random() < 0.7 else random.choice(NAMES)
    if random.random() < 0.3:
        n = n.lower()            # people often type names in lower case; Mini copies them as typed
    s["name"] = n
    u = pick(f"my name is {n}", f"i am {n}", f"call me {n}", f"I'm {n}", f"this is {n}", f"hi, i am {n}")
    b = pick(f"Nice to meet you, {n}!", f"Hello {n}! How can I help you?", f"Hi {n}, it's great to meet you.")
    turns = [(u, b, KEEP_CASE)]
    if random.random() < 0.45:
        turns += recall_name(s)
    return turns


def recall_name(s):
    u = pick("what is my name", "do you remember my name", "who am i", "say my name", "what's my name")
    if "name" in s:
        n = s["name"]
        b = pick(f"Your name is {n}.", f"You are {n}!", f"You told me your name is {n}.")
    else:
        b = "You haven't told me your name yet. What is it?"
    return [(u, b)]


def abilities(s):
    u = pick("what can you do", "how can you help me", "what are you good at", "help")
    b = pick("I can chat with you, tell jokes, and do simple math.",
             "I can talk with you, tell a joke, or add small numbers.",
             "I'm a tiny model, so I can chat a little, tell jokes, and do easy sums.")
    return [(u, b)]


def creator(s):
    u = pick("who made you", "who created you", "who built you", "where do you come from")
    b = pick("I was trained from scratch on a small computer.",
             "Someone built me from scratch to learn how language models work.")
    return [(u, b)]


def joke(s):
    u = pick("tell me a joke", "say something funny", "make me laugh", "do you know a joke", "joke please")
    turns = [(u, random.choice(JOKES))]
    if random.random() < 0.5:
        turns.append((pick("haha", "lol", "that's funny", "good one"),
                      pick("Glad you liked it!", "Hehe, I have more if you want.", "Thanks!")))
    return turns


def math(s):
    a, c = random.randint(0, 9), random.randint(0, 9)
    if random.random() < 0.6:
        u = pick(f"what is {a} plus {c}", f"what is {a} + {c}", f"what's {a} plus {c}",
                 f"add {a} and {c}", f"{a} + {c}", f"{a} plus {c}")
        b = pick(f"{a} plus {c} is {a + c}.", f"{a} plus {c} equals {a + c}.")
    else:
        a, c = max(a, c), min(a, c)
        u = pick(f"what is {a} minus {c}", f"what is {a} - {c}", f"what's {a} minus {c}",
                 f"{a} - {c}", f"{a} minus {c}")
        b = pick(f"{a} minus {c} is {a - c}.", f"{a} minus {c} equals {a - c}.")
    return [(u, b)]


def favorite(s):
    if random.random() < 0.5:
        u = pick("what is your favorite color", "which color do you like", "favorite color?")
        b = pick("I like blue, like the sky.", "My favorite color is blue.")
        c = random.choice(COLORS)
        u2 = pick(f"i like {c}", f"mine is {c}", f"my favorite color is {c}", f"i love {c}")
        b2 = pick(f"Nice, {c} is a great choice.", f"Oh, {c} is a lovely color!", f"I think {c} is beautiful too.")
    else:
        u = pick("what is your favorite food", "what food do you like", "do you eat food")
        b = pick("I don't eat, but pizza sounds fun.", "I can't eat, but people say pizza is great.")
        f = random.choice(FOODS)
        u2 = pick(f"i love {f}", f"i like {f}", f"my favorite food is {f}", f"i really like {f}")
        b2 = pick(f"Yum, {f} sounds delicious!", f"Oh, {f} is a great choice!", f"Mmm, {f} is so tasty.")
    return [(u, b), (u2, b2)]


def echo(s):
    """Pure copying practice: 'repeat after me: ...'."""
    words = [random.choice(WORDS) if random.random() < 0.7 else made_up_name().lower()
             for _ in range(random.randint(1, 3))]
    p = " ".join(words)
    u = pick(f"repeat after me: {p}", f"say {p}", f"can you say {p}", f"please say {p}")
    b = pick(p, f"Okay! {p}", f"Sure: {p}")
    return [(u, b)]


def fact(s):
    u = pick("tell me a fact", "tell me something interesting", "teach me something", "fun fact")
    return [(u, random.choice(FACTS))]


def unknown(s):
    u = pick("what is the weather today", "what time is it", "who won the match", "what is the capital of peru",
             "how far is mars", "what is quantum physics", "what is the stock price", "explain gravity")
    b = pick("I'm a tiny model, so I don't know that. Sorry!",
             "Sorry, I can't look that up. I only know a few simple things.",
             "I don't know about that yet. I'm still very small.")
    return [(u, b)]


def thanks(s):
    u = pick("thanks", "thank you", "thank you so much", "thx", "great, thanks")
    b = pick("You're welcome!", "Happy to help!", "Anytime!", "No problem!")
    return [(u, b)]


def bye(s):
    u = pick("bye", "goodbye", "see you", "see you later", "good night", "i have to go")
    n = f", {s['name']}" if "name" in s and random.random() < 0.7 else ""
    b = pick(f"Goodbye{n}! Have a nice day.", f"See you later{n}!", f"Bye{n}! Take care.")
    return [(u, b)]


# Repeated entries make a topic more common.
MIDDLE = [how_are_you, bot_name, user_name, user_name, recall_name, abilities, creator, joke, joke,
          math, math, math, math, favorite, favorite, fact, unknown, thanks, echo]


def conversation():
    s = {}
    turns = greeting(s) if random.random() < 0.7 else []
    for topic in random.sample(MIDDLE, k=random.randint(1, 4)):
        turns += topic(s)
    if random.random() < 0.6:
        turns += bye(s)
    return "".join(f"User: {casual(t[0], keep_case=len(t) > 2)}\nBot: {t[1]}\n" for t in turns) + "\n"


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--name", default="chat_v2", help="writes datasets/<name>.txt")
    p.add_argument("--chars", type=int, default=2_000_000, help="approximate dataset size")
    p.add_argument("--seed", type=int, default=0)
    args = p.parse_args()

    random.seed(args.seed)
    parts, total = [], 0
    while total < args.chars:
        c = conversation()
        parts.append(c)
        total += len(c)
    DATASETS.mkdir(exist_ok=True)
    out = DATASETS / f"{args.name}.txt"
    out.write_text("".join(parts), encoding="utf-8")
    print(f"wrote {len(parts):,} conversations, {total:,} chars -> {out}")


if __name__ == "__main__":
    main()
