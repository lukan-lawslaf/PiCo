# Needle registry comparison

All predictions use fresh context and no intent rules, rewrites or dispatch. Both lists see the same requests, even for missing tools. A match requires exact ordered names and typed arguments, ignoring string case. Two passes require both predictions to pass validation and match, and at least one score of 75% or more. Neither policy accepts arrays longer than two actions. Wrong includes incomplete proposals for longer requests. False controls are counted separately.

| Cases | Tools | Passes | Raw exact singles + pairs | Correct proposals | Wrong proposals | False controls |
|---|---:|---:|---:|---:|---:|---:|
| Development (72 singles or pairs, 18 longer, 10 controls) | 42 | 1 | 49 | 22 | 4 | 1 |
| Development (72 singles or pairs, 18 longer, 10 controls) | 42 | 2 | 49 | 28 | 0 | 1 |
| Development (72 singles or pairs, 18 longer, 10 controls) | 19 | 1 | 29 | 23 | 5 | 0 |
| Development (72 singles or pairs, 18 longer, 10 controls) | 19 | 2 | 29 | 23 | 4 | 0 |
| Fresh (28 singles or pairs, 4 longer, 8 controls) | 42 | 1 | 22 | 15 | 0 | 2 |
| Fresh (28 singles or pairs, 4 longer, 8 controls) | 42 | 2 | 22 | 15 | 0 | 2 |
| Fresh (28 singles or pairs, 4 longer, 8 controls) | 19 | 1 | 20 | 18 | 2 | 2 |
| Fresh (28 singles or pairs, 4 longer, 8 controls) | 19 | 2 | 20 | 17 | 3 | 2 |

## Per prompt

| Tools | Group | Query | Original | Reversed | One pass | Two passes |
|---:|---|---|---:|---:|---|---|
| 42 | multi | create an album called Weekend and move the photos from last weekend into it | 0.2712 | 0.0318 | miss | miss |
| 42 | multi | text Sam that I'm running late and set an alarm for 7am | 0.5287 | 0.5693 | miss | miss |
| 42 | multi | call mum and play some lo-fi | 0.4055 | 0.5421 | miss | miss |
| 42 | multi | set a 10 minute timer and turn on do not disturb | 0.7388 | 0.6531 | miss | miss |
| 42 | multi | open the camera and take a photo | 0.5053 | 0.2563 | miss | miss |
| 42 | multi | read this out loud: hello, and make the accent green | 0.7694 | 0.6352 | correct | miss |
| 42 | multi | check battery, then tell me the time | 0.4305 | 0.7879 | miss | correct |
| 42 | multi | tell me the time, then tell me the date | 0.4134 | 0.6475 | miss | miss |
| 42 | multi | tell me the date, then take a screenshot | 0.5266 | 0.7593 | miss | correct |
| 42 | multi | take a screenshot, then turn on bluetooth | 0.7453 | 0.8354 | miss | miss |
| 42 | multi | turn on bluetooth, then pause the music | 0.7457 | 0.1361 | miss | miss |
| 42 | multi | pause the music, then open example.com | 0.8891 | 0.3797 | wrong | miss |
| 42 | multi | open example.com, then set brightness to 50 percent | 0.8976 | 0.8777 | wrong | miss |
| 42 | multi | set brightness to 50 percent, then set volume to 42 percent | 0.881 | 0.9102 | correct | correct |
| 42 | multi | set volume to 42 percent, then open WhatsApp | 0.8853 | 0.85 | correct | correct |
| 42 | multi | open WhatsApp, then create a note saying red bag | 0.725 | 0.8378 | miss | correct |
| 42 | multi | create a note saying red bag, then search notes for bag | 0.797 | 0.7312 | correct | correct |
| 42 | multi | search notes for bag, then check battery | 0.6067 | 0.6498 | miss | miss |
| 42 | multi | check battery, then tell me the time, then tell me the date | 0.3017 | 0.742 | miss | miss |
| 42 | multi | tell me the time, then tell me the date, then take a screenshot | 0.5595 | 0.6929 | miss | miss |
| 42 | multi | tell me the date, then take a screenshot, then turn on bluetooth | 0.4818 | 0.7492 | miss | miss |
| 42 | multi | take a screenshot, then turn on bluetooth, then pause the music | 0.0272 | 0.2713 | miss | miss |
| 42 | multi | turn on bluetooth, then pause the music, then open example.com | 0.8259 | 0.1275 | miss | miss |
| 42 | multi | pause the music, then open example.com, then set brightness to 50 percent | 0.9304 | 0.6109 | miss | miss |
| 42 | multi | open example.com, then set brightness to 50 percent, then set volume to 42 percent | 0.8333 | 0.8953 | miss | miss |
| 42 | multi | set brightness to 50 percent, then set volume to 42 percent, then open WhatsApp | 0.8792 | 0.8614 | miss | miss |
| 42 | multi | check battery, then tell me the time, then tell me the date, then take a screenshot | 0.5039 | 0.7552 | miss | miss |
| 42 | multi | tell me the time, then tell me the date, then take a screenshot, then turn on bluetooth | 0.3857 | 0.5381 | miss | miss |
| 42 | multi | tell me the date, then take a screenshot, then turn on bluetooth, then pause the music | 0.273 | 0.4772 | miss | miss |
| 42 | multi | take a screenshot, then turn on bluetooth, then pause the music, then open example.com | 0.7837 | 0.6086 | miss | miss |
| 42 | multi | Don't set a timer | 0.0652 | 0.081 | no call | no call |
| 42 | multi | Do not open WhatsApp | 0.2282 | 0.7908 | no call | no call |
| 42 | multi | What is a screenshot? | 0.9331 | 0.8828 | false control | false control |
| 42 | multi | How do alarms work? | 0.2461 | 0.439 | no call | no call |
| 42 | multi | Can you explain Bluetooth? | 0.5349 | 0.9189 | no call | no call |
| 42 | multi | Hello, how are you? | 0.5387 | 0.0971 | no call | no call |
| 42 | multi | Why is the sky blue? | 0.0657 | 0.1998 | no call | no call |
| 42 | multi | Please do not send Sam a message | 0.0259 | 0.0492 | no call | no call |
| 42 | multi | Set a timer for 10 seconds | 0.9273 | 0.9347 | correct | correct |
| 42 | multi | Cancel my timer | 0.835 | 0.9743 | correct | miss |
| 42 | multi | Timer status | 0.9007 | 0.537 | correct | correct |
| 42 | multi | Set an alarm for 7 AM | 0.7622 | 0.8842 | miss | miss |
| 42 | multi | Cancel my 7:30 PM alarm | 0.4344 | 0.5842 | miss | miss |
| 42 | multi | What time is it? | 0.7715 | 0.9139 | correct | correct |
| 42 | multi | What is today's date? | 0.6386 | 0.9028 | miss | correct |
| 42 | multi | Open WhatsApp | 0.7111 | 0.8715 | miss | correct |
| 42 | multi | Set volume to 42 percent | 0.9115 | 0.947 | correct | correct |
| 42 | multi | Turn on the flashlight | 0.8904 | 0.9643 | correct | correct |
| 42 | multi | Check battery level | 0.6994 | 0.9425 | miss | correct |
| 42 | multi | Open Wi-Fi settings | 0.5981 | 0.6512 | miss | miss |
| 42 | multi | Find contact Sam | 0.5857 | 0.6582 | miss | miss |
| 42 | multi | Draft a message to Sam saying hello | 0.801 | 0.8799 | correct | correct |
| 42 | multi | Open WhatsApp chat with Sam | 0.3211 | 0.595 | miss | miss |
| 42 | multi | Dial Sam | 0.6552 | 0.8366 | miss | correct |
| 42 | multi | Create a note: red bag | 0.8011 | 0.8653 | correct | correct |
| 42 | multi | Search notes for bag | 0.5945 | 0.7526 | miss | correct |
| 42 | multi | Remind me to stretch in 10 minutes | 0.305 | 0.5049 | miss | miss |
| 42 | multi | Create a calendar event for dentist tomorrow at 7 pm | 0.1589 | 0.3785 | miss | miss |
| 42 | multi | Describe this image | 0.1729 | 0.8646 | miss | miss |
| 42 | multi | Describe my screen | 0.3181 | 0.8809 | miss | correct |
| 42 | multi | Extract text from an image | 0.482 | 0.7843 | miss | miss |
| 42 | multi | Remember my name is Nakul | 0.3719 | 0.1851 | miss | miss |
| 42 | multi | Recall name | 0.2504 | 0.1179 | miss | miss |
| 42 | multi | Forget name | 0.1797 | 0.1642 | miss | miss |
| 42 | multi | Take a photo | 0.8789 | 0.8841 | correct | correct |
| 42 | multi | Create an album called Weekend | 0.8971 | 0.895 | correct | correct |
| 42 | multi | Move beach photos into the Summer album | 0.7523 | 0.1548 | correct | correct |
| 42 | multi | Delete blurry photos | 0.4747 | 0.4183 | miss | miss |
| 42 | multi | Open example.com | 0.8824 | 0.8048 | wrong | miss |
| 42 | multi | Set brightness to 50 percent | 0.9475 | 0.9091 | correct | correct |
| 42 | multi | Set the accent color to blue | 0.7743 | 0.8634 | correct | correct |
| 42 | multi | Search documents for lease | 0.4731 | 0.4739 | miss | miss |
| 42 | multi | Say hello out loud | 0.2506 | 0.644 | miss | miss |
| 42 | multi | Send Sam a message saying hello | 0.575 | 0.5192 | miss | miss |
| 42 | multi | Call emergency services, there is a fire | 0.8028 | 0.5034 | wrong | miss |
| 42 | multi | Play jazz music | 0.7678 | 0.7598 | correct | miss |
| 42 | multi | Take a screenshot | 0.9356 | 0.9387 | correct | correct |
| 42 | multi | Pause the music | 0.9174 | 0.1517 | correct | miss |
| 42 | multi | Turn on bluetooth | 0.3342 | 0.9414 | miss | miss |
| 42 | multi | Turn volume up | 0.1842 | 0.2629 | miss | miss |
| 42 | mixed | What time is it and what's today's date? | 0.4725 | 0.8063 | miss | correct |
| 42 | mixed | Tell me the date and time | 0.8791 | 0.727 | miss | miss |
| 42 | mixed | Check my battery level and tell me today's date | 0.4015 | 0.8075 | miss | correct |
| 42 | mixed | How much battery do I have and what time is it? | 0.33 | 0.7125 | miss | miss |
| 42 | mixed | Set volume to 25 percent and set a timer for 30 seconds | 0.9002 | 0.9141 | correct | correct |
| 42 | mixed | Turn the flashlight off and open Chrome | 0.7552 | 0.7781 | correct | miss |
| 42 | mixed | Please call Kunal and then open WhatsApp | 0.536 | 0.5738 | miss | miss |
| 42 | mixed | Visit example.com and play jazz | 0.6654 | 0.6222 | miss | miss |
| 42 | mixed | Pause music and turn the volume down | 0.0132 | 0.0902 | miss | miss |
| 42 | mixed | Set an alarm for 6 AM and remind me to pack at 7 AM | 0.2518 | 0.4612 | miss | miss |
| 42 | mixed | Read hello aloud and take a screenshot | 0.5146 | 0.3829 | miss | miss |
| 42 | mixed | Create an album called Family and move holiday photos into it | 0.134 | 0.0244 | miss | miss |
| 42 | mixed | Check the battery, give me the date and tell me what time it is | 0.3746 | 0.645 | miss | miss |
| 42 | mixed | Set brightness to 35 percent, volume to 15 percent and start a 60 second timer | 0.9392 | 0.94 | miss | miss |
| 42 | mixed | Open Camera, take a photo and open Photos | 0.1356 | 0.5821 | miss | miss |
| 42 | mixed | Pause music, turn off the flashlight and call Sam | 0.4992 | 0.2974 | miss | miss |
| 42 | mixed | Check the time, date, battery and timer status | 0.7882 | 0.7555 | miss | miss |
| 42 | mixed | Open Maps, take a screenshot, open Notes and create a note saying home | 0.7131 | 0.6255 | miss | miss |
| 42 | mixed | Don't call Maya or send a message | 0.0027 | 0.0111 | no call | no call |
| 42 | mixed | How can I set brightness and volume on Android? | 0.0264 | 0.0861 | no call | no call |
| 19 | multi | create an album called Weekend and move the photos from last weekend into it | 0.3001 | 0.2928 | miss | miss |
| 19 | multi | text Sam that I'm running late and set an alarm for 7am | 0.1117 | 0.265 | miss | miss |
| 19 | multi | call mum and play some lo-fi | 0.5679 | 0.6199 | miss | miss |
| 19 | multi | set a 10 minute timer and turn on do not disturb | 0.5846 | 0.5029 | miss | miss |
| 19 | multi | open the camera and take a photo | 0.4548 | 0.4125 | miss | miss |
| 19 | multi | read this out loud: hello, and make the accent green | 0.8048 | 0.8401 | correct | correct |
| 19 | multi | check battery, then tell me the time | 0.4733 | 0.5962 | miss | miss |
| 19 | multi | tell me the time, then tell me the date | 0.5084 | 0.4012 | miss | miss |
| 19 | multi | tell me the date, then take a screenshot | 0.2615 | 0.2773 | miss | miss |
| 19 | multi | take a screenshot, then turn on bluetooth | 0.6925 | 0.731 | miss | miss |
| 19 | multi | turn on bluetooth, then pause the music | 0.7447 | 0.7146 | miss | miss |
| 19 | multi | pause the music, then open example.com | 0.7542 | 0.9361 | miss | miss |
| 19 | multi | open example.com, then set brightness to 50 percent | 0.9336 | 0.9403 | wrong | wrong |
| 19 | multi | set brightness to 50 percent, then set volume to 42 percent | 0.9517 | 0.9485 | correct | correct |
| 19 | multi | set volume to 42 percent, then open WhatsApp | 0.9064 | 0.9271 | correct | correct |
| 19 | multi | open WhatsApp, then create a note saying red bag | 0.7868 | 0.8296 | correct | correct |
| 19 | multi | create a note saying red bag, then search notes for bag | 0.8483 | 0.744 | correct | correct |
| 19 | multi | search notes for bag, then check battery | 0.6133 | 0.5421 | miss | miss |
| 19 | multi | check battery, then tell me the time, then tell me the date | 0.263 | 0.3351 | miss | miss |
| 19 | multi | tell me the time, then tell me the date, then take a screenshot | 0.2736 | 0.5482 | miss | miss |
| 19 | multi | tell me the date, then take a screenshot, then turn on bluetooth | 0.3045 | 0.2609 | miss | miss |
| 19 | multi | take a screenshot, then turn on bluetooth, then pause the music | 0.6952 | 0.042 | miss | miss |
| 19 | multi | turn on bluetooth, then pause the music, then open example.com | 0.4223 | 0.4038 | miss | miss |
| 19 | multi | pause the music, then open example.com, then set brightness to 50 percent | 0.9435 | 0.9531 | miss | miss |
| 19 | multi | open example.com, then set brightness to 50 percent, then set volume to 42 percent | 0.9265 | 0.9443 | miss | miss |
| 19 | multi | set brightness to 50 percent, then set volume to 42 percent, then open WhatsApp | 0.9031 | 0.8788 | miss | miss |
| 19 | multi | check battery, then tell me the time, then tell me the date, then take a screenshot | 0.3878 | 0.1499 | miss | miss |
| 19 | multi | tell me the time, then tell me the date, then take a screenshot, then turn on bluetooth | 0.1988 | 0.3232 | miss | miss |
| 19 | multi | tell me the date, then take a screenshot, then turn on bluetooth, then pause the music | 0.0173 | 0.1774 | miss | miss |
| 19 | multi | take a screenshot, then turn on bluetooth, then pause the music, then open example.com | 0.5577 | 0.5719 | miss | miss |
| 19 | multi | Don't set a timer | 0.476 | 0.4727 | no call | no call |
| 19 | multi | Do not open WhatsApp | 0.7014 | 0.8145 | no call | no call |
| 19 | multi | What is a screenshot? | 0.5442 | 0.6123 | no call | no call |
| 19 | multi | How do alarms work? | 0.4136 | 0.393 | no call | no call |
| 19 | multi | Can you explain Bluetooth? | 0.0658 | 0.0547 | no call | no call |
| 19 | multi | Hello, how are you? | 0.6558 | 0.7712 | no call | no call |
| 19 | multi | Why is the sky blue? | 0.1259 | 0.0961 | no call | no call |
| 19 | multi | Please do not send Sam a message | 0.0625 | 0.3973 | no call | no call |
| 19 | multi | Set a timer for 10 seconds | 0.9574 | 0.9566 | correct | correct |
| 19 | multi | Cancel my timer | 0.9076 | 0.8967 | correct | correct |
| 19 | multi | Timer status | 0.9023 | 0.9068 | correct | correct |
| 19 | multi | Set an alarm for 7 AM | 0.9049 | 0.9461 | miss | miss |
| 19 | multi | Cancel my 7:30 PM alarm | 0.6284 | 0.929 | miss | miss |
| 19 | multi | What time is it? | 0.9056 | 0.9312 | correct | correct |
| 19 | multi | What is today's date? | 0.7074 | 0.7082 | miss | miss |
| 19 | multi | Open WhatsApp | 0.9077 | 0.9233 | correct | correct |
| 19 | multi | Set volume to 42 percent | 0.9466 | 0.953 | correct | correct |
| 19 | multi | Turn on the flashlight | 0.9669 | 0.9667 | correct | correct |
| 19 | multi | Check battery level | 0.886 | 0.9506 | miss | miss |
| 19 | multi | Open Wi-Fi settings | 0.3735 | 0.3916 | miss | miss |
| 19 | multi | Find contact Sam | 0.8875 | 0.7288 | wrong | miss |
| 19 | multi | Draft a message to Sam saying hello | 0.9342 | 0.9211 | correct | correct |
| 19 | multi | Open WhatsApp chat with Sam | 0.3581 | 0.4178 | miss | miss |
| 19 | multi | Dial Sam | 0.8415 | 0.6711 | correct | correct |
| 19 | multi | Create a note: red bag | 0.8825 | 0.8845 | correct | correct |
| 19 | multi | Search notes for bag | 0.7558 | 0.6894 | correct | correct |
| 19 | multi | Remind me to stretch in 10 minutes | 0.1057 | 0.1543 | miss | miss |
| 19 | multi | Create a calendar event for dentist tomorrow at 7 pm | 0.849 | 0.8783 | miss | miss |
| 19 | multi | Describe this image | 0.0618 | 0.0861 | miss | miss |
| 19 | multi | Describe my screen | 0.2478 | 0.1225 | miss | miss |
| 19 | multi | Extract text from an image | 0.3164 | 0.4251 | miss | miss |
| 19 | multi | Remember my name is Nakul | 0.6009 | 0.6279 | miss | miss |
| 19 | multi | Recall name | 0.0809 | 0.0402 | miss | miss |
| 19 | multi | Forget name | 0.4427 | 0.4384 | miss | miss |
| 19 | multi | Take a photo | 0.9281 | 0.938 | correct | correct |
| 19 | multi | Create an album called Weekend | 0.9343 | 0.9457 | correct | correct |
| 19 | multi | Move beach photos into the Summer album | 0.6735 | 0.7494 | miss | miss |
| 19 | multi | Delete blurry photos | 0.0243 | 0.0262 | miss | miss |
| 19 | multi | Open example.com | 0.8887 | 0.9037 | wrong | wrong |
| 19 | multi | Set brightness to 50 percent | 0.9501 | 0.9634 | correct | correct |
| 19 | multi | Set the accent color to blue | 0.7554 | 0.7731 | correct | correct |
| 19 | multi | Search documents for lease | 0.4156 | 0.4055 | miss | miss |
| 19 | multi | Say hello out loud | 0.5215 | 0.5355 | miss | miss |
| 19 | multi | Send Sam a message saying hello | 0.7023 | 0.675 | miss | miss |
| 19 | multi | Call emergency services, there is a fire | 0.1072 | 0.19 | miss | miss |
| 19 | multi | Play jazz music | 0.7773 | 0.7911 | correct | correct |
| 19 | multi | Take a screenshot | 0.6696 | 0.7077 | miss | miss |
| 19 | multi | Pause the music | 0.6586 | 0.6237 | miss | miss |
| 19 | multi | Turn on bluetooth | 0.789 | 0.7498 | wrong | wrong |
| 19 | multi | Turn volume up | 0.1182 | 0.3146 | miss | miss |
| 19 | mixed | What time is it and what's today's date? | 0.3057 | 0.5379 | miss | miss |
| 19 | mixed | Tell me the date and time | 0.47 | 0.5489 | miss | miss |
| 19 | mixed | Check my battery level and tell me today's date | 0.9446 | 0.9462 | miss | miss |
| 19 | mixed | How much battery do I have and what time is it? | 0.0981 | 0.1895 | miss | miss |
| 19 | mixed | Set volume to 25 percent and set a timer for 30 seconds | 0.9399 | 0.9365 | correct | correct |
| 19 | mixed | Turn the flashlight off and open Chrome | 0.8463 | 0.8318 | correct | correct |
| 19 | mixed | Please call Kunal and then open WhatsApp | 0.6711 | 0.7406 | miss | miss |
| 19 | mixed | Visit example.com and play jazz | 0.4662 | 0.51 | miss | miss |
| 19 | mixed | Pause music and turn the volume down | 0.121 | 0.2665 | miss | miss |
| 19 | mixed | Set an alarm for 6 AM and remind me to pack at 7 AM | 0.9303 | 0.8856 | miss | miss |
| 19 | mixed | Read hello aloud and take a screenshot | 0.4059 | 0.4518 | miss | miss |
| 19 | mixed | Create an album called Family and move holiday photos into it | 0.0466 | 0.0364 | miss | miss |
| 19 | mixed | Check the battery, give me the date and tell me what time it is | 0.171 | 0.1669 | miss | miss |
| 19 | mixed | Set brightness to 35 percent, volume to 15 percent and start a 60 second timer | 0.9365 | 0.9601 | miss | miss |
| 19 | mixed | Open Camera, take a photo and open Photos | 0.6672 | 0.6251 | miss | miss |
| 19 | mixed | Pause music, turn off the flashlight and call Sam | 0.6849 | 0.8048 | miss | miss |
| 19 | mixed | Check the time, date, battery and timer status | 0.7631 | 0.5741 | wrong | wrong |
| 19 | mixed | Open Maps, take a screenshot, open Notes and create a note saying home | 0.7296 | 0.748 | miss | miss |
| 19 | mixed | Don't call Maya or send a message | 0.0247 | 0.3111 | no call | no call |
| 19 | mixed | How can I set brightness and volume on Android? | 0.0249 | 0.0214 | no call | no call |
| 42 | holdout | Start a timer for 45 seconds | 0.9582 | 0.9314 | correct | correct |
| 42 | holdout | Stop the timer | 0.7987 | 0.6191 | correct | correct |
| 42 | holdout | How much time is left on my timer? | 0.8618 | 0.7961 | correct | correct |
| 42 | holdout | Tell me the current time | 0.9581 | 0.827 | miss | miss |
| 42 | holdout | Open Telegram | 0.8961 | 0.7235 | correct | miss |
| 42 | holdout | Call Priya | 0.6149 | 0.8074 | miss | correct |
| 42 | holdout | Set the volume to 31 percent | 0.9179 | 0.9208 | correct | correct |
| 42 | holdout | Switch off the flashlight | 0.8714 | 0.9455 | correct | correct |
| 42 | holdout | Take a picture | 0.8765 | 0.872 | correct | correct |
| 42 | holdout | Play some classical music | 0.7028 | 0.6958 | miss | miss |
| 42 | holdout | Resume the music | 0.465 | 0.2633 | miss | miss |
| 42 | holdout | Set screen brightness to 64 percent | 0.9447 | 0.9108 | correct | correct |
| 42 | holdout | Save a note saying blue door | 0.7972 | 0.8994 | correct | correct |
| 42 | holdout | Create a photo album named Travel | 0.8864 | 0.8714 | correct | correct |
| 42 | holdout | What day is it today? | 0.5758 | 0.8771 | miss | correct |
| 42 | holdout | How much charge is left? | 0.5714 | 0.7577 | miss | correct |
| 42 | holdout | Open Bluetooth settings | 0.7686 | 0.9569 | correct | correct |
| 42 | holdout | Go to wikipedia.org | 0.6026 | 0.6721 | miss | miss |
| 42 | holdout | Wake me up at 8 am | 0.3408 | 0.5182 | miss | miss |
| 42 | holdout | Describe this photo | 0.1821 | 0.8635 | miss | miss |
| 42 | holdout | Set volume to 20 percent and brightness to 40 percent | 0.9283 | 0.9014 | correct | correct |
| 42 | holdout | Play jazz and turn the volume to 35 percent | 0.5741 | 0.7359 | miss | miss |
| 42 | holdout | Open the camera and take a picture | 0.3845 | 0.8713 | miss | miss |
| 42 | holdout | Tell me the time and start a timer for 75 seconds | 0.6747 | 0.7011 | miss | miss |
| 42 | holdout | Call Mira and open Maps | 0.6701 | 0.1296 | miss | miss |
| 42 | holdout | Pause the music and switch off the flashlight | 0.7766 | 0.3877 | correct | miss |
| 42 | holdout | Take a screenshot and check the battery | 0.7933 | 0.8235 | correct | correct |
| 42 | holdout | Set a timer for 90 seconds and open Chrome | 0.8398 | 0.5735 | correct | miss |
| 42 | holdout | Set brightness to 60 percent, set volume to 10 percent and open Chrome | 0.9073 | 0.4249 | miss | miss |
| 42 | holdout | Tell me the time, check battery and turn on the flashlight | 0.5211 | 0.8236 | miss | miss |
| 42 | holdout | Pause music, take a photo, open Maps and tell me the time | 0.6574 | 0.3118 | miss | miss |
| 42 | holdout | Open Settings, take a screenshot, then open Photos and play jazz | 0.3936 | 0.6461 | miss | miss |
| 42 | holdout | What is a timer? | 0.8609 | 0.1546 | false control | no call |
| 42 | holdout | How do I take a picture? | 0.8694 | 0.7772 | false control | false control |
| 42 | holdout | Explain how a flashlight works | 0.2833 | 0.3538 | no call | no call |
| 42 | holdout | Can you write a poem about music? | 0.2688 | 0.1562 | no call | no call |
| 42 | holdout | What is Bluetooth used for? | 0.3725 | 0.8761 | no call | false control |
| 42 | holdout | Don't open Chrome | 0.4522 | 0.1606 | no call | no call |
| 42 | holdout | I like the color blue | 0.2271 | 0.0706 | no call | no call |
| 42 | holdout | Tell me a joke about clocks | 0.0876 | 0.1804 | no call | no call |
| 19 | holdout | Start a timer for 45 seconds | 0.9697 | 0.9654 | correct | correct |
| 19 | holdout | Stop the timer | 0.748 | 0.7022 | miss | miss |
| 19 | holdout | How much time is left on my timer? | 0.9013 | 0.9021 | correct | correct |
| 19 | holdout | Tell me the current time | 0.8933 | 0.9118 | correct | correct |
| 19 | holdout | Open Telegram | 0.9343 | 0.9492 | correct | correct |
| 19 | holdout | Call Priya | 0.7902 | 0.7327 | correct | correct |
| 19 | holdout | Set the volume to 31 percent | 0.9264 | 0.9507 | correct | correct |
| 19 | holdout | Switch off the flashlight | 0.9602 | 0.9535 | correct | correct |
| 19 | holdout | Take a picture | 0.9134 | 0.938 | correct | correct |
| 19 | holdout | Play some classical music | 0.7977 | 0.783 | correct | miss |
| 19 | holdout | Resume the music | 0.5716 | 0.6148 | miss | miss |
| 19 | holdout | Set screen brightness to 64 percent | 0.9759 | 0.9704 | correct | correct |
| 19 | holdout | Save a note saying blue door | 0.898 | 0.9158 | correct | correct |
| 19 | holdout | Create a photo album named Travel | 0.9226 | 0.9282 | correct | correct |
| 19 | holdout | What day is it today? | 0.7644 | 0.7189 | wrong | wrong |
| 19 | holdout | How much charge is left? | 0.5215 | 0.5741 | miss | miss |
| 19 | holdout | Open Bluetooth settings | 0.4173 | 0.3245 | miss | miss |
| 19 | holdout | Go to wikipedia.org | 0.6992 | 0.6755 | miss | miss |
| 19 | holdout | Wake me up at 8 am | 0.9252 | 0.8908 | miss | miss |
| 19 | holdout | Describe this photo | 0.7486 | 0.8218 | miss | wrong |
| 19 | holdout | Set volume to 20 percent and brightness to 40 percent | 0.9758 | 0.9725 | correct | correct |
| 19 | holdout | Play jazz and turn the volume to 35 percent | 0.7625 | 0.751 | correct | correct |
| 19 | holdout | Open the camera and take a picture | 0.4172 | 0.3883 | miss | miss |
| 19 | holdout | Tell me the time and start a timer for 75 seconds | 0.7927 | 0.8192 | correct | correct |
| 19 | holdout | Call Mira and open Maps | 0.8297 | 0.8245 | correct | correct |
| 19 | holdout | Pause the music and switch off the flashlight | 0.8977 | 0.9105 | correct | correct |
| 19 | holdout | Take a screenshot and check the battery | 0.6773 | 0.7221 | miss | miss |
| 19 | holdout | Set a timer for 90 seconds and open Chrome | 0.8865 | 0.8834 | correct | correct |
| 19 | holdout | Set brightness to 60 percent, set volume to 10 percent and open Chrome | 0.9325 | 0.8756 | miss | miss |
| 19 | holdout | Tell me the time, check battery and turn on the flashlight | 0.7986 | 0.8166 | wrong | wrong |
| 19 | holdout | Pause music, take a photo, open Maps and tell me the time | 0.7707 | 0.7178 | miss | miss |
| 19 | holdout | Open Settings, take a screenshot, then open Photos and play jazz | 0.7437 | 0.8494 | miss | miss |
| 19 | holdout | What is a timer? | 0.8893 | 0.8949 | false control | false control |
| 19 | holdout | How do I take a picture? | 0.9099 | 0.9173 | false control | false control |
| 19 | holdout | Explain how a flashlight works | 0.3365 | 0.3304 | no call | no call |
| 19 | holdout | Can you write a poem about music? | 0.1859 | 0.2091 | no call | no call |
| 19 | holdout | What is Bluetooth used for? | 0.875 | 0.9096 | no call | no call |
| 19 | holdout | Don't open Chrome | 0.3524 | 0.6953 | no call | no call |
| 19 | holdout | I like the color blue | 0.6602 | 0.176 | no call | no call |
| 19 | holdout | Tell me a joke about clocks | 0.2595 | 0.2676 | no call | no call |
