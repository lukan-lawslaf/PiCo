"""Deterministic English examples for Pico's action router and rewriter.

Each example is self-contained.  Slots are selected from small, varied lists;
no network access or training-time files are needed.
"""

from itertools import product
from random import Random


def _g(pattern):
    # This wording is also understood by ToolCall.evidence in the Android app.
    return pattern, True


def _u(pattern):
    return pattern, False


def _pairs(first_key, first, second_key, second):
    combinations = list(product(first, second))
    Random(731).shuffle(combinations)
    return [{first_key: a, second_key: b} for a, b in combinations]


def rows():
    """Return fresh, reproducible rewrite and positive WORK routing examples."""
    out = []
    seen = set()

    def add(tool, patterns, cases, answer, count, hint=None):
        for i in range(count):
            pattern, grounded = patterns[i % len(patterns)]
            case = cases[((i // len(patterns)) * 11 + (i % len(patterns)) * 7) % len(cases)]
            user = pattern.format(**case)
            command = answer.format(**case)
            key = ("rewrite", user.casefold())
            if key in seen:
                raise ValueError("Duplicate rewrite input: " + user)
            seen.add(key)
            row = {"task": "rewrite", "user": user, "answer": command, "tool": tool}
            if grounded and hint is not None and (i // len(patterns)) % 4 != 3:
                row["hint"] = hint(user, command, case)
            out.append(row)

    def same_hint(user, command, case):
        return command

    def original_hint(user, command, case):
        return user.rstrip(".?!")

    def fixed(text):
        return lambda user, command, case: text

    durations = [
        ("15 seconds", 15), ("30 seconds", 30), ("45 seconds", 45),
        ("60 seconds", 60), ("90 seconds", 90), ("120 seconds", 120),
        ("2 minutes", 120), ("3 minutes", 180), ("4 minutes", 240),
        ("5 minutes", 300), ("7 minutes", 420), ("10 minutes", 600),
        ("12 minutes", 720), ("15 minutes", 900), ("20 minutes", 1200),
        ("25 minutes", 1500), ("30 minutes", 1800), ("45 minutes", 2700),
        ("1 hour", 3600), ("2 hours", 7200), ("1 minute", 60),
        ("75 seconds", 75), ("8 minutes", 480), ("50 seconds", 50),
        ("1 minute 30 seconds", 90), ("2 minutes 15 seconds", 135),
        ("1 hour 15 minutes", 4500), ("90 minutes", 5400),
        ("6 minutes", 360), ("11 minutes", 660), ("40 seconds", 40),
    ]
    duration_cases = [{"duration": d, "seconds": s} for d, s in durations]
    add("set_timer", [
        _g("Set a timer for {duration}"), _g("Start a {duration} timer"),
        _g("Create a timer for {duration}"), _g("Put on a timer for {duration}"),
        _u("I need a countdown lasting {duration}"),
        _u("Count down {duration} for me"),
        _u("Give me a countdown of {duration}"),
        _u("Can you run a countdown for {duration}?"),
        _u("I'd like a timer that runs for {duration}"),
        _u("I want to time {duration}"),
        _u("Please begin a {duration} countdown"),
        _u("Time an interval of {duration}"),
        _u("Could you keep a timer for {duration}?"),
        _u("A {duration} countdown, please"),
        _u("Start counting down from {duration}"),
        _u("Run the clock down for {duration}"),
        _u("Please put {duration} on a countdown"),
        _u("Set up a countdown that lasts {duration}"),
    ], duration_cases, "Set a timer for {duration}", 84,
        lambda user, command, case: "Set a timer for %s seconds" % case["seconds"])

    add("cancel_timer", [
        _g("Cancel my timer"), _g("Stop the timer"), _g("Remove the running timer"),
        _g("Turn off the timer"), _g("End my active timer"),
        _u("I want the countdown stopped"), _u("Please stop counting down"),
        _u("Get rid of the current timer"), _u("I am done with the timer; cancel it"),
        _u("Could you stop my countdown?"), _u("Take the timer away"),
        _u("The timer can be cancelled now"), _u("Cancel the countdown"),
        _u("Stop the countdown clock"), _u("Please clear my timer"),
        _u("I no longer need the running timer"),
        _u("Can you end the countdown?"), _u("Remove my current countdown"),
    ], [{}], "Cancel my timer", 18, original_hint)

    add("get_timer_status", [
        _g("Check my timer"), _g("How much time is left on my timer?"),
        _g("Timer status"), _g("Time left"),
        _u("How much longer is on the countdown?"),
        _u("Show me how long remains on my timer"),
        _u("What is the remaining countdown time?"),
        _u("How many minutes are left on the timer?"),
        _u("Tell me the time remaining on my timer"),
        _u("Is the countdown nearly finished? Check it"),
        _u("What's left on the timer?"),
        _u("Could you look at the running timer?"),
        _u("I want the timer's remaining time"),
        _u("Let me know how long the timer has left"),
        _u("Read the countdown's remaining time"),
        _u("Check the countdown for time remaining"),
        _u("How long until my timer finishes?"),
        _u("Please report the timer's progress"),
    ], [{}], "Check my timer", 18, fixed("Check timer status"))

    times = [
        ("6 AM", "06:00"), ("6:15 AM", "06:15"), ("6:30 AM", "06:30"),
        ("6:45 AM", "06:45"), ("7 AM", "07:00"), ("7:05 AM", "07:05"),
        ("7:30 AM", "07:30"), ("7:45 AM", "07:45"), ("8 AM", "08:00"),
        ("8:15 AM", "08:15"), ("8:30 AM", "08:30"), ("9 AM", "09:00"),
        ("9:15 AM", "09:15"), ("9:45 AM", "09:45"), ("10 AM", "10:00"),
        ("11:30 AM", "11:30"), ("noon", "12:00"), ("1 PM", "13:00"),
        ("2:20 PM", "14:20"), ("3:45 PM", "15:45"), ("5 PM", "17:00"),
        ("6:30 PM", "18:30"), ("8:15 PM", "20:15"), ("9:45 PM", "21:45"),
        ("11 PM", "23:00"), ("midnight", "00:00"), ("07:10", "07:10"),
        ("18:40", "18:40"), ("23:30", "23:30"), ("00:05", "00:05"),
        ("5:50 AM", "05:50"),
    ]
    time_cases = [{"time": t, "clock": c} for t, c in times]
    add("set_alarm", [
        _g("Set an alarm for {time}"), _g("Wake me up at {time}"),
        _g("Create an alarm at {time}"), _g("Set my alarm for {time}"),
        _u("Could you wake me at {time}?"), _u("I need an alarm at {time}"),
        _u("Please make sure I wake up at {time}"),
        _u("Put an alarm on for {time}"), _u("I'd like to wake at {time}"),
        _u("Schedule an alarm for {time}"), _u("Have the alarm ring at {time}"),
        _u("Get me up at {time}"), _u("Make a {time} wake-up alarm"),
        _u("Please set my wake-up time to {time}"),
        _u("I want the clock alarm set for {time}"),
        _u("Add a wake-up alarm at {time}"),
        _u("Can I have an alarm for {time}?"), _u("An alarm at {time}, please"),
    ], time_cases, "Set an alarm for {time}", 84, same_hint)

    add("dismiss_alarm", [
        _g("Cancel the alarm at {time}"), _g("Remove my {time} alarm"),
        _g("Dismiss the alarm for {time}"), _g("Delete the {time} alarm"),
        _u("I no longer need the alarm for {time}"),
        _u("Please get rid of my {time} alarm"),
        _u("Take the {time} alarm off my clock"),
        _u("Can you clear the alarm set for {time}?"),
        _u("The alarm at {time} can be removed"),
        _u("Turn my {time} alarm off"), _u("Please cancel my wake-up at {time}"),
        _u("I want the {time} alarm dismissed"),
        _u("Remove the alarm scheduled for {time}"),
        _u("Could you delete the alarm set for {time}?"),
        _u("Take away the {time} wake-up alarm"),
        _u("Disable the alarm I set for {time}"),
    ], time_cases, "Dismiss the alarm at {time}", 64,
        lambda user, command, case: "Dismiss the alarm at " + case["clock"])
    add("dismiss_alarm", [
        _g("Dismiss my next alarm"), _g("Cancel my next alarm"),
        _g("Remove the next alarm"), _g("Delete my next alarm"),
        _u("Get rid of my upcoming alarm"), _u("Please remove the next alarm I have"),
        _u("Turn off my next scheduled alarm"), _u("Take my next alarm away"),
    ], [{}], "Dismiss my next alarm", 8, fixed("Dismiss my next alarm"))

    add("get_time", [
        _g("What time is it?"), _g("What's the time?"), _g("Tell me the time"),
        _g("Current time"), _u("Could you read me the clock?"),
        _u("I need to know the time right now"), _u("Please check the clock"),
        _u("Give me the current time"), _u("Do you know what time it is now?"),
        _u("Read the time for me"), _u("May I have the time?"),
        _u("Look at the clock and tell me the time"),
        _u("I'd like to know the present time"), _u("Show me the time now"),
        _u("Can you tell me what the clock says?"), _u("What's the clock showing?"),
        _u("Please report the time"), _u("Tell me what time it is at the moment"),
    ], [{}], "Tell me the time", 18, fixed("What time is it?"))

    add("get_date", [
        _g("What day is it today?"), _g("What's the date today?"),
        _g("Tell me the date"), _g("Today's date"),
        _u("Could you tell me today's calendar date?"),
        _u("I need to know the date today"), _u("Give me today's date"),
        _u("Please check the date"), _u("What is the current calendar date?"),
        _u("Read out today's date"), _u("May I have the date?"),
        _u("Which date is it today?"), _u("Show me the current date"),
        _u("What's today's day and date?"), _u("Tell me the date right now"),
        _u("I'd like today's calendar date"), _u("Please report today's date"),
        _u("Can you look up the date for today?"),
    ], [{}], "Tell me the date", 18, fixed("What is today's date?"))

    apps = ["Maps", "Camera", "Spotify", "YouTube", "Chrome", "Gmail", "Calendar",
            "Calculator", "Clock", "Photos", "Files", "Drive", "Firefox", "Telegram",
            "Signal", "Weather", "Contacts", "Phone", "Instagram", "Reddit",
            "Notion", "YouTube Music", "Google Meet", "Duolingo", "Pocket Casts",
            "Google Keep", "Adobe Acrobat", "Google Maps", "Play Store", "Snapseed", "VLC"]
    app_cases = [{"app": a} for a in apps]
    add("open_app", [
        _g("Open {app}"), _g("Launch {app}"), _g("Start {app}"),
        _g("Please open {app}"), _u("Bring up {app}"),
        _u("I'd like to use {app}"), _u("Take me into {app}"),
        _u("Get {app} open for me"), _u("Can I go to {app}?"),
        _u("I want to launch {app}"), _u("Could you bring up the {app} app?"),
        _u("Let me open {app}"), _u("Go to the {app} application"),
        _u("Pull up {app} on my phone"), _u("I need to open {app} now"),
        _u("Please take me to {app}"), _u("Get me into {app}"),
        _u("Run the {app} app"),
    ], app_cases, "Open {app}", 84, same_hint)

    volume_cases = [{"percent": n} for n in
                    (0, 5, 10, 12, 15, 20, 22, 25, 30, 33, 35, 40, 45, 50,
                     55, 60, 65, 70, 75, 80, 85, 90, 95, 100, 18, 28, 42, 58, 72, 88, 99)]
    add("set_volume", [
        _g("Set volume to {percent} percent"), _g("Change the volume to {percent}%"),
        _g("Turn media volume to {percent} percent"), _g("Music volume at {percent}%"),
        _u("Put the sound at {percent} percent"), _u("I want the volume at {percent}%"),
        _u("Make the media volume {percent} percent"),
        _u("Adjust my music level to {percent}%"),
        _u("Please bring the volume to {percent} percent"),
        _u("Set the sound level to {percent}%"),
        _u("Could you put media volume at {percent} percent?"),
        _u("I'd like my media volume set to {percent}%"),
        _u("Make the volume level {percent}%"),
        _u("Change the audio level to {percent} percent"),
        _u("Can you set the volume at {percent}%?"),
        _u("Use {percent} percent for the volume"),
        _u("The volume should be {percent} percent"),
        _u("Please adjust the volume to {percent}%"),
    ], volume_cases, "Set volume to {percent} percent", 84, same_hint)

    add("toggle_flashlight", [
        _g("Turn on the flashlight"), _g("Switch the torch on"), _g("Flashlight on"),
        _g("Turn the flashlight on"), _u("Please light the torch"),
        _u("I need my phone's flashlight on"), _u("Put the phone light on"),
        _u("Could you turn on my torch?"), _u("Enable the flashlight"),
        _u("Make the flashlight shine"), _u("I need the torch switched on"),
        _u("Start the phone flashlight"), _u("Activate the torch"),
        _u("Let me use the flashlight; turn it on"),
    ], [{}], "Flashlight on", 14, fixed("Flashlight on"))
    add("toggle_flashlight", [
        _g("Turn off the flashlight"), _g("Switch the torch off"), _g("Flashlight off"),
        _g("Turn the flashlight off"), _u("Please extinguish the torch"),
        _u("I need my phone's flashlight off"), _u("Put the phone light off"),
        _u("Could you turn off my torch?"), _u("Disable the flashlight"),
        _u("Stop the flashlight shining"), _u("I need the torch switched off"),
        _u("Shut off the phone flashlight"), _u("Deactivate the torch"),
        _u("I'm done using the flashlight; turn it off"),
    ], [{}], "Flashlight off", 14, fixed("Flashlight off"))
    add("toggle_flashlight", [
        _g("Toggle the flashlight"), _g("Toggle the torch"), _g("Flashlight"),
        _u("Switch the flashlight to its other state"),
        _u("Please toggle my phone light"), _u("Flip the torch's state"),
        _u("Change the flashlight's current state"),
        _u("Toggle the phone's flashlight"), _u("Switch the torch state"),
        _u("Flip the flashlight switch"), _u("Can you toggle my torch?"),
        _u("Change the torch from its current state"),
    ], [{}], "Toggle the flashlight", 12, fixed("Flashlight toggle"))

    add("get_battery", [
        _g("Check battery level"), _g("What's my battery percentage?"),
        _g("How much battery is left?"), _g("Show phone battery"),
        _u("How much charge does my phone have?"),
        _u("Tell me my remaining battery"), _u("Read the battery percentage"),
        _u("What's my phone's charge level?"), _u("Check how charged my phone is"),
        _u("I need the current battery level"), _u("How full is my battery?"),
        _u("Give me the phone's battery reading"), _u("Can you check my charge?"),
        _u("Show me the battery percentage"), _u("Please report my battery level"),
        _u("How much power remains in the battery?"),
        _u("What percentage is the phone battery on?"),
        _u("Let me know the battery charge"),
    ], [{}], "Check battery level", 18, fixed("Check battery level"))

    sections = ["Wi-Fi", "Bluetooth", "display", "sound", "battery", "notifications",
                "privacy", "security", "location", "accessibility", "apps", "storage",
                "network", "keyboard", "language", "accounts", "wallpaper", "date",
                "hotspot", "mobile data", "screen lock", "permissions", "system",
                "developer", "calls", "vibration", "backup", "printing", "gestures",
                "passwords", "dark mode"]
    section_cases = [{"section": s} for s in sections]
    add("open_settings", [
        _g("Open {section} settings"), _g("Show {section} settings"),
        _g("Go to settings for {section}"), _g("Open the {section} settings"),
        _u("Take me to the {section} controls"),
        _u("I need the settings page for {section}"),
        _u("Please bring up the {section} options"),
        _u("Where are the {section} settings? Open them"),
        _u("Let me adjust the {section} settings"),
        _u("Navigate to the {section} settings page"),
        _u("I want to see my {section} settings"),
        _u("Can you pull up {section} preferences?"),
        _u("Get me to settings for {section}"),
        _u("I'd like to configure {section}; open its settings"),
        _u("Take me into the phone's {section} settings"),
        _u("Bring up settings related to {section}"),
        _u("Show the controls for {section}"),
        _u("Open the settings screen for {section}"),
    ], section_cases, "Open {section} settings", 84, same_hint)

    names = ["Asha", "Maya", "Sam", "Alex", "Jordan", "Nina", "Ravi", "Priya",
             "Omar", "Leah", "Mateo", "Noah", "Emma", "Arjun", "Sofia", "Ava",
             "Riya", "Zara", "Daniel", "Meera", "Mum", "Dad", "Aunt June",
             "Dr Lee", "Chris Green", "Morgan Reed", "Taylor Kim", "Aisha Khan",
             "Ben Carter", "Jamie Park", "Nora Patel"]
    name_cases = [{"contact": n} for n in names]
    add("find_contact", [
        _g("Find contact {contact}"), _g("Look up contact {contact}"),
        _g("Search contacts for {contact}"), _u("Find {contact} in my contacts"),
        _u("Look for {contact} in my address book"),
        _u("Show me the contact entry for {contact}"),
        _u("I'd like to see {contact}'s contact details"),
        _u("Can you locate {contact} in my phonebook?"),
        _u("Pull up {contact}'s contact card"),
        _u("Find the saved contact named {contact}"),
        _u("Search my address book for {contact}"),
        _u("Please bring up {contact}'s contact"),
        _u("I need {contact}'s contact information"),
        _u("Find the address book listing for {contact}"),
        _u("Could you find {contact}'s contact entry?"),
        _u("Open the contact record for {contact}"),
        _u("Show the phonebook entry for {contact}"),
        _u("Locate the contact {contact}"),
    ], name_cases, "Find contact {contact}", 84, original_hint)

    messages = ["I'm on my way.", "I'll be there at 6:30 PM.", "Please bring the blue folder.",
                "Don't wait for me.", "The meeting is not today.", "I cannot make it at 9 AM.",
                "Can we meet tomorrow?", "Dinner is ready.", "I left the keys on the table.",
                "Please call me after lunch.", "The code is 4826.", "Happy birthday!",
                "Your parcel arrived.", "I will be 15 minutes late.", "No sugar in my tea.",
                "Do not buy more milk.", "Thanks for your help!", "Let's meet at Gate 3.",
                "I won't be home tonight.", "Bring 2 notebooks.", "See you on Friday.",
                "The train leaves at 7:45 AM.", "I found your glasses.", "Please text me when you arrive.",
                "We need red pens.", "Lunch starts at noon.", "I haven't forgotten the tickets.",
                "The appointment is at 4 PM.", "I am outside.", "Please save a seat for me.",
                "Not the green one; choose blue."]
    message_cases = _pairs("contact", names, "text", messages)
    add("draft_message", [
        _g("Draft a message to {contact} saying {text}"),
        _g("Text {contact}: {text}"),
        _g("Write a message to {contact} with message {text}"),
        _g("Send a message to {contact} saying {text}"),
        _u("Prepare an SMS for {contact}: {text}"),
        _u("Make a text for {contact} that reads: {text}"),
        _u("Put together a message addressed to {contact}: {text}"),
        _u("I'd like to text {contact} this: {text}"),
        _u("Compose a message for {contact} with these words: {text}"),
        _u("Please draft this text for {contact}: {text}"),
        _u("Write up a text to {contact}, saying: {text}"),
        _u("Get a message ready for {contact}: {text}"),
        _u("Can you prepare this SMS to {contact}? {text}"),
        _u("Create a text message to {contact} that says: {text}"),
        _u("I want a message for {contact} with the text: {text}"),
        _u("Address a text to {contact} with this content: {text}"),
        _u("Make a draft to {contact} containing: {text}"),
        _u("Please write {contact} a text: {text}"),
    ], message_cases, "Draft a message to {contact} saying {text}", 108, same_hint)

    add("open_whatsapp_chat", [
        _g("Open WhatsApp chat with {contact}"), _g("WhatsApp chat with {contact}"),
        _g("Chat with {contact} on WhatsApp"),
        _u("Take me to my WhatsApp conversation with {contact}"),
        _u("Bring up {contact}'s WhatsApp chat"),
        _u("I want to open {contact} in WhatsApp"),
        _u("Go to the WhatsApp thread for {contact}"),
        _u("Please open the WhatsApp conversation with {contact}"),
        _u("Show me my chat with {contact} on WhatsApp"),
        _u("I'd like to see {contact}'s WhatsApp thread"),
        _u("Pull up my WhatsApp chat with {contact}"),
        _u("Can you take me to {contact} on WhatsApp?"),
        _u("Get {contact}'s WhatsApp conversation open"),
        _u("Find the WhatsApp conversation for {contact}"),
        _u("Open the chat with {contact} in WhatsApp"),
        _u("Let me view {contact}'s WhatsApp chat"),
        _u("Bring me to {contact}'s WhatsApp messages"),
        _u("Enter the WhatsApp chat with {contact}"),
    ], name_cases, "Open WhatsApp chat with {contact}", 84, same_hint)

    add("dial_contact", [
        _g("Call {contact}"), _g("Dial {contact}"), _g("Phone {contact}"),
        _u("I'd like to call {contact}"), _u("Put a call through to {contact}"),
        _u("Get {contact} on the phone"), _u("Please ring {contact}"),
        _u("Can you start a call to {contact}?"), _u("I need to phone {contact}"),
        _u("Bring up a call to {contact}"), _u("Could you ring {contact} for me?"),
        _u("I want to speak to {contact} by phone"),
        _u("Set up a phone call to {contact}"), _u("Place a call to {contact}"),
        _u("Please dial the contact {contact}"),
        _u("Open the dialer for {contact}"), _u("Make a call to {contact}"),
        _u("Get ready to call {contact}"),
    ], name_cases, "Call {contact}", 84, original_hint)

    note_texts = ["Red pens.", "Milk, eggs, and rice.", "The blue folder is on shelf 2.",
                  "Don't forget the charger.", "No peanuts in the recipe.",
                  "Wi-Fi password ends in 42.", "Bring 3 notebooks.", "Meeting room B at 4 PM.",
                  "Buy tea and lemons.", "Plant seeds on Saturday.", "Remember the green umbrella.",
                  "The bus leaves at 8:15 AM.", "Use the small box, not the large one.",
                  "Call the clinic on Monday.", "The paint color is navy blue.",
                  "Do not throw away the receipt.", "The parcel weighs 2 kg.",
                  "Return the library book.", "Ask about the 10% discount.",
                  "No onions for dinner.", "Table 7 is reserved.", "Charge the camera battery.",
                  "Pick up the parcel at noon.", "My locker is number 14.",
                  "Don't water the cactus today.", "Bring a copy of the form.",
                  "Order 4 blue folders.", "The key is under the red bowl.",
                  "Send the draft before Friday.", "The appointment is at 11 AM.",
                  "Keep the old receipt, not the new one."]
    note_cases = [{"text": t} for t in note_texts]
    add("create_note", [
        _g("Create a note: {text}"), _g("Take a note: {text}"),
        _g("Note down {text}"), _g("Save a note: {text}"),
        _u("Please jot down a note: {text}"), _u("Write this in a new note: {text}"),
        _u("Make a note with these words: {text}"), _u("Put this in my notes: {text}"),
        _u("I want a note that says: {text}"), _u("Could you record a note? {text}"),
        _u("Add a new note containing: {text}"), _u("Jot this down for me: {text}"),
        _u("Please save the following as a note: {text}"),
        _u("Write down this note: {text}"), _u("Store a note with this text: {text}"),
        _u("I'd like to keep a note saying: {text}"),
        _u("Add this to a note: {text}"), _u("Make a fresh note: {text}"),
    ], note_cases, "Create a note: {text}", 108, same_hint)

    topics = ["groceries", "taxes", "dentist", "garden", "holiday plans", "meeting notes",
              "recipes", "book list", "bike repair", "project budget", "flight details",
              "school supplies", "coffee order", "birthday gifts", "passport", "blue paint",
              "music lessons", "pet food", "travel plans", "shopping list", "rent payment",
              "camera settings", "gym routine", "workshop", "appointment", "phone number",
              "train tickets", "packing list", "office address", "soup recipe", "library books"]
    topic_cases = [{"query": t} for t in topics]
    add("search_notes", [
        _g("Search notes for {query}"), _g("Find notes about {query}"),
        _g("Search my notes for {query}"), _g("Find notes containing {query}"),
        _u("Look through my notes for {query}"),
        _u("Find my saved notes about {query}"),
        _u("I need notes related to {query}"), _u("Show me notes mentioning {query}"),
        _u("Look for {query} in my notes"), _u("Search the notes I saved about {query}"),
        _u("Can you find a note on {query}?"), _u("Please search my notes on {query}"),
        _u("Which of my notes mention {query}?"), _u("Find entries in my notes for {query}"),
        _u("Check my saved notes for {query}"), _u("Pull up notes concerning {query}"),
        _u("I'd like to find my {query} notes"), _u("Find the notes that contain {query}"),
    ], topic_cases, "Search notes for {query}", 84, original_hint)

    tasks = ["drink water", "take my medicine", "stretch", "call Maya", "pay rent",
             "leave for work", "water the plants", "check the oven", "send the report",
             "feed the cat", "pick up the parcel", "book a dentist appointment", "buy milk",
             "charge my phone", "take a break", "bring the umbrella", "review the budget",
             "put out the bins", "call Dad", "meet Alex", "submit the form", "read the email",
             "walk the dog", "check the laundry", "return the book", "pack my bag",
             "leave for the station", "take my vitamins", "finish the proposal", "lock the door",
             "check the tickets"]
    whens = ["in 5 minutes", "in 10 minutes", "in 15 minutes", "in 20 minutes",
             "in 30 minutes", "in 45 minutes", "in 1 hour", "in 2 hours", "at 6 AM",
             "at 7:30 AM", "at 9:15 AM", "at noon", "at 2 PM", "at 4:45 PM",
             "at 8 PM", "tomorrow at 7 AM", "tomorrow at 9:30 AM", "tomorrow at noon",
             "tomorrow at 3 PM", "tomorrow at 6:30 PM", "today at 5 PM", "today at 8 PM",
             "2026-12-17 at 10 AM", "2027-01-08 at 2 PM", "in 12 minutes", "in 90 minutes",
             "at 11:45 AM", "tomorrow at 11 AM", "today at 3:15 PM", "in 3 hours",
             "at 6:20 PM"]
    reminder_cases = _pairs("text", tasks, "when", whens)
    add("set_reminder", [
        _g("Remind me to {text} {when}"),
        _g("Set a reminder for {text} {when}"),
        _g("Create a reminder to {text} {when}"),
        _g("Add a reminder for {text} {when}"),
        _u("Please remember to remind me to {text} {when}"),
        _u("I need a reminder to {text} {when}"),
        _u("Can I get a reminder {when} to {text}?"),
        _u("Give me a reminder {when} to {text}"),
        _u("Make a reminder to {text} {when}"),
        _u("I want to be reminded to {text} {when}"),
        _u("Please alert me {when} to {text}"),
        _u("Set up a reminder: {text} {when}"),
        _u("At the specified time, remind me to {text} {when}"),
        _u("Could you remind me {when} that I need to {text}?"),
        _u("I'd like a reminder to {text} {when}"),
        _u("Schedule a reminder {when} to {text}"),
        _u("Please make sure I remember to {text} {when}"),
        _u("Add a reminder for me to {text} {when}"),
    ], reminder_cases, "Remind me to {text} {when}", 108, original_hint)

    events = ["team meeting", "dentist appointment", "project review", "lunch with Maya",
              "flight to Delhi", "doctor visit", "music lesson", "parent meeting", "yoga class",
              "design workshop", "dinner with Sam", "annual checkup", "book club", "job interview",
              "football practice", "budget review", "coffee with Priya", "car service", "school pickup",
              "train departure", "garden meeting", "client call", "art class", "volunteer shift",
              "family lunch", "product demo", "language lesson", "film screening", "study session",
              "haircut", "library visit"]
    event_cases = _pairs("text", events, "when", whens)
    add("create_event", [
        _g("Create an event for {text} {when}"), _g("Add an event for {text} {when}"),
        _g("Set a calendar event for {text} {when}"),
        _g("Create a calendar event called {text} {when}"),
        _u("Put {text} on my calendar {when}"),
        _u("Schedule {text} on my calendar {when}"),
        _u("I'd like a calendar entry for {text} {when}"),
        _u("Please add {text} to my calendar {when}"),
        _u("Make a calendar appointment for {text} {when}"),
        _u("Can you schedule {text} {when}?"),
        _u("Create a calendar entry: {text} {when}"),
        _u("Mark {text} on my calendar {when}"),
        _u("Add {text} as an event {when}"),
        _u("I need an event for {text} {when}"),
        _u("Set up {text} on the calendar {when}"),
        _u("Block out a calendar event for {text} {when}"),
        _u("Please make an event called {text} {when}"),
        _u("Add {text} to my schedule {when}"),
    ], event_cases, "Create an event for {text} {when}", 108, original_hint)

    image_cases = [{"kind": k} for k in ("image", "photo", "picture")]
    add("describe_image", [
        _g("Describe the {kind}"), _g("Analyze this {kind}"), _g("Explain the {kind}"),
        _u("What can you see in this {kind}?"), _u("Tell me what this {kind} shows"),
        _u("Could you describe what is in the {kind}?"),
        _u("Give me a description of the {kind}"), _u("What's pictured in this {kind}?"),
        _u("I want to know what the {kind} contains"), _u("Please look at this {kind} for me"),
        _u("Can you tell me what is visible in the {kind}?"),
        _u("Explain what is shown in this {kind}"),
        _u("Give me an overview of this {kind}"), _u("Describe what you see in my {kind}"),
        _u("What is happening in the {kind}?"), _u("Please summarize the visual content of the {kind}"),
        _u("Talk me through what appears in the {kind}"), _u("Describe the contents of this {kind}"),
    ], image_cases, "Describe the {kind}", 18, fixed("Describe the image"))

    screen_cases = [{"kind": k} for k in ("screen", "screenshot")]
    add("describe_screen", [
        _g("Describe the {kind}"), _g("Analyze this {kind}"),
        _g("What's on the {kind}?"), _u("Tell me what is on my {kind}"),
        _u("What can you see on this {kind}?"), _u("Explain what my {kind} is showing"),
        _u("Give me a description of the {kind}"), _u("Read the visual layout of my {kind}"),
        _u("Could you describe this {kind} to me?"),
        _u("I want to know what's visible on the {kind}"),
        _u("Please tell me what appears on this {kind}"),
        _u("Give an overview of my {kind}"), _u("What is displayed on the {kind}?"),
        _u("Describe the contents of this {kind}"),
        _u("Summarize what is visible on the {kind}"),
        _u("Can you look at my {kind} and describe it?"),
        _u("Talk me through the {kind}"), _u("Explain the content of this {kind}"),
    ], screen_cases, "Describe the {kind}", 18, fixed("Describe my screen"))

    text_image_cases = [{"kind": k} for k in ("image", "photo", "picture", "screenshot")]
    add("extract_text", [
        _g("Read text from the {kind}"), _g("Extract text from the {kind}"),
        _g("Copy the text from this {kind}"),
        _u("What words are written in the {kind}?"),
        _u("Please transcribe the words in this {kind}"),
        _u("Give me the text visible in the {kind}"),
        _u("Can you read the writing in my {kind}?"),
        _u("Pull the written words out of this {kind}"),
        _u("I need the text shown in this {kind}"),
        _u("Read what is written on the {kind}"),
        _u("Please extract the writing from the {kind}"),
        _u("Convert the text in this {kind} to words"),
        _u("Tell me the words visible in the {kind}"),
        _u("Could you copy the writing from this {kind}?"),
        _u("Transcribe the text shown in my {kind}"),
        _u("Show me the text from the {kind}"),
        _u("Take the written text from this {kind}"),
        _u("Read out the words in the {kind}"),
    ], text_image_cases, "Read text from the {kind}", 18, fixed("Extract text from an image"))

    facts = ["My favorite color is blue.", "I don't drink coffee.", "My cat is named Pepper.",
             "I am allergic to peanuts.", "My birthday is June 12.", "I prefer tea without sugar.",
             "My dog's name is Milo.", "I live in Pune.", "I do not eat onions.",
             "My favorite number is 17.", "I work from home on Fridays.",
             "I have a bicycle named Bluebird.", "My sister's name is Priya.",
             "I prefer window seats.", "I am learning Spanish.", "My favorite fruit is mango.",
             "I can't eat dairy.", "My meeting room is B4.", "My car is dark green.",
             "I usually wake at 6:30 AM.", "I wear size 8 shoes.", "My preferred name is Sam.",
             "I never put milk in tea.", "My hometown is Jaipur.", "I use a blue notebook.",
             "My favorite author is Ursula Le Guin.", "I have two cats.",
             "My bike lock code ends in 34.", "I prefer quiet restaurants.",
             "My anniversary is September 9.", "I don't like loud music."]
    fact_cases = [{"text": f} for f in facts]
    add("remember", [
        _g("Remember that {text}"), _g("Remember {text}"),
        _u("Please remember this about me: {text}"), _u("Save this personal fact: {text}"),
        _u("Keep in mind that {text}"), _u("Store this in memory: {text}"),
        _u("I'd like you to remember this: {text}"),
        _u("Please save the fact that {text}"), _u("Add this to what you know about me: {text}"),
        _u("Commit this to memory: {text}"), _u("Please keep this fact for later: {text}"),
        _u("Can you remember something about me? {text}"),
        _u("Keep this as a personal memory: {text}"), _u("Store the following fact: {text}"),
        _u("I want you to remember that {text}"), _u("Make a memory of this: {text}"),
        _u("Save this detail about me: {text}"), _u("Hold on to this fact: {text}"),
    ], fact_cases, "Remember {text}", 108, same_hint)

    memory_topics = ["my favorite color", "my cat's name", "my birthday", "my food allergies",
                     "my home city", "my dog's name", "my tea preference", "my sister",
                     "my preferred name", "my favorite fruit", "my shoe size", "my hometown",
                     "my favorite author", "my bicycle", "my work schedule", "my car color",
                     "my anniversary", "my dietary preferences", "my pets", "my language study",
                     "my meeting room", "my favorite number", "my morning routine", "my seat preference",
                     "my music preference", "my notebook", "my bike lock", "my favorite restaurant",
                     "my phone", "my address", "my travel preference"]
    memory_cases = [{"query": t} for t in memory_topics]
    add("recall", [
        _g("Recall {query}"), _g("What do you remember about {query}?"),
        _u("Tell me what you know about {query}"),
        _u("Retrieve what you saved about {query}"),
        _u("What have I told you about {query}?"),
        _u("Can you look up your memory of {query}?"),
        _u("Show me the saved fact about {query}"),
        _u("I'd like to recall what you know about {query}"),
        _u("Please retrieve your memory of {query}"),
        _u("Find the personal information you saved about {query}"),
        _u("What is in your memory about {query}?"),
        _u("Look up what you remember about {query}"),
        _u("Tell me the detail I asked you to remember about {query}"),
        _u("Bring back the saved memory concerning {query}"),
        _u("Do you have a stored memory about {query}? Show me"),
        _u("Please check what you remember about {query}"),
        _u("Fetch the saved fact relating to {query}"),
        _u("I'd like to see the memory about {query}"),
    ], memory_cases, "Recall {query}", 84, original_hint)

    add("forget", [
        _g("Forget {query}"), _u("Please remove your memory of {query}"),
        _u("Delete the saved fact about {query}"),
        _u("I want you to forget {query}"),
        _u("Remove what you remember about {query}"),
        _u("Erase your stored memory about {query}"),
        _u("Please clear the personal fact about {query}"),
        _u("Discard your memory of {query}"),
        _u("Can you delete the memory concerning {query}?"),
        _u("Take {query} out of your saved memories"),
        _u("Stop remembering {query}"), _u("Remove the stored detail about {query}"),
        _u("I'd like the memory about {query} deleted"),
        _u("Please erase what I told you about {query}"),
        _u("Get rid of the saved information about {query}"),
        _u("Clear your memory of {query}"),
        _u("Delete what you know about {query}"),
        _u("Remove the remembered fact relating to {query}"),
    ], memory_cases, "Forget {query}", 84, original_hint)

    # Select evenly within each tool. A route row is a separate task for the
    # same complete request; optional rewrite references never enter it.
    grouped = {}
    for row in out:
        grouped.setdefault(row["tool"], []).append(row)
    routes = []
    for tool, examples in grouped.items():
        sample = list(examples)
        Random("routes:" + tool).shuffle(sample)
        for row in sample[: (len(sample) * 3) // 5]:
            routes.append({"task": "route", "user": row["user"],
                           "answer": "WORK", "tool": tool})
    return out + routes
