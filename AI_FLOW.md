# AI flow

Status: built, 2026-12-25. Tested with real models through OpenRouter. The current instructions for payments, and those for reading a line, were not sent to a real AI yet (see Results). What happens from first launch to later changes. See [PLAN.md](PLAN.md) for the idea and rules, and [SPEC_FORMAT.md](SPEC_FORMAT.md) for the JSON the AI returns.

## What the AI does and doesn't do

The AI shapes the interface, and reads a line about a payment if the user taps for it. It can't read, change or delete financial data, and it can't save anything: what it fills in waits until the user has checked and saved it.

| The user asks | What happens |
|---|---|
| "Show my spending by category" | The AI returns a changed interface |
| "What can this app do?" | The AI explains, using the catalog. Nothing changes |
| "How much did I spend on food?" | The AI can't see the data, so it says so and offers a component that shows it |
| "Lunch 20 from cash" | The AI fills it in. The chat shows it with Save, Edit and Dismiss |
| "I bought lunch" | The AI asks how much |
| "Delete my last expense" | Not possible through chat. The AI says where to tap |
| "Scan my receipts" | The AI says where that is: in the form for a new transaction. Nothing changes |

The rest of the app works without the AI and without a connection.

## First launch

1. **Welcome.** One screen that says the app builds itself around what the user needs, and offers its two languages.
2. **Currency.** The one of the app's language and the one of the phone's region are first in the list. The user picks one. It can be changed later. Whether the app has several is a choice in the next step.
3. **What the user needs.** One screen with the question "What do you want to use this app for?" and six things to pick, such as budgets or bills. Income and expenses is picked already.
   - "Show my app" builds a layout with exactly that, without the AI. The Full layout has every part once, so the app takes out what wasn't picked (`spec/Picks.kt`). Only income and expenses gives the Basic layout, only bills the Bills layout.
   - If there is a key already, the choice becomes the first request to the AI instead.
   - "Describe it to the AI instead" leads to the next two steps.
4. **Connect the AI.** The user pastes their API key, or goes back to the choice.
   - The screen links to the provider's page for creating a key.
   - It says what is sent to the provider (see Privacy).
   - The first real request shows whether the key works. There is no separate test call.
5. **Chat.** Full screen, with the same question. Three examples can be tapped:
   - "I just want to record what I spend"
   - "I want to manage budgets and several accounts"
   - "What can this app do?"

   Tapping an example doesn't call the AI. The first two open the Basic and Budgets layouts, and the third shows the overview (below).
6. **First interface.** The layout for the choice, or the AI's first valid interface, opens as the home screen.

**Without a key**, the chat shows the overview and a button to connect the AI. Under "Ready-made layouts", the user can pick again what they need, starting from what they have, or change to Basic, Bills, Budgets or Full. Either replaces the current layout. These are handwritten specs, the same ones used to test the renderer. They can connect the AI later and continue from the layout they have.

## What can this app do?

A layout hides most of the app, so there has to be one place that lists all of it. It is in the chat, because the chat is one tap away on every screen, whatever the layout is.

- **It is a card with every feature**, where the layout has it or that it doesn't, and what is waiting there, such as "2 unpaid". A tap opens it, hidden or not (see "One app, many layouts" in [DESIGN.md](DESIGN.md)).
- **It is worked out when it is seen.** The message only stores that the card belongs to it, so an old one is still right after the layout changed. What it shows isn't sent to the AI, only its text.
- **Hidden features have a button "Show"** if there is a key. It sends a normal request, so the change can be undone.
- It opens from an example, from the question mark at the top of the chat and from the settings. The AI isn't needed for it. The AI can't show it by itself yet.

**Clarifying questions.** If the request is too vague to act on, the AI may ask one question, returned as an `answer`. After that it builds something simple instead of asking again.

## Changing the interface later

The chat opens from a button on every screen. Each request goes through the same steps:

1. **Send.** The chat shows that the AI is working. The user can cancel and keep using the app.
2. **Validate.** The app checks the response against every rule in SPEC_FORMAT.md. If it fails, the errors go back to the AI once.
   Then it takes out what another screen shows as well (`spec/Repeats.kt`): the same component stays where the user sees it first, and a plain list of transactions is only in the history and, short, on the start screen. A tab without anything left goes away. The instructions say the same, but the AI tends to keep a tab and fill it.
3. **Compare.** The app compares component IDs between the current and new specs and lists what was added, changed, moved or removed. The list comes from the app, not from the AI's message, so it is always accurate.
4. **Confirm removals.** If anything would be removed, the app shows the list and asks first. Otherwise it applies the change right away.
5. **Apply.** The new spec is saved, and the chat shows the AI's message, the list of changes, a Show me button and an Undo button.
6. **Pick items.** For each `ask_user`, the chat shows a button to pick a source, budget post or category on the device. If the user doesn't, the component shows the same button.

Undo goes back one step. It is noted in the chat, so the AI knows the change was rejected. If the same message also changed settings, it puts those back, too.

Removing a component never deletes data. It only hides that part of the interface.

## Changing settings

The user can also write "shake to add a transaction" or "back up every week". The AI names a setting and a value from a fixed list (`ai/AppSettings.kt`), and the app does the rest (`settings/AppSettingsDesk.kt`).

- **Harmless ones change right away,** and Undo puts them back, unless the user has set them differently since. The chat shows what really happened, whatever the AI says.
- **What needs more than a yes is left to the user:** a folder, a Google account, a permission, or data that goes to Google. The chat then shows the real switch from the settings, below the message. The AI can never turn those on.
- **Deleting, importing and API keys aren't in the list,** so the chat can't touch them.
- **The AI isn't told what the settings are.** It only sees in the conversation what was asked for and what became of it.

## Adding a transaction

The form for a new transaction starts with a line, such as "lunch 45k from cash". What the user writes there fills in the fields below it, and only Save records anything.

The **quick entry** (`ui/form/QuickEntry.kt`) works like a short talk. It opens by holding an add button or, if the user turns that on, by shaking the phone while the app is on the screen. At first there is only a box to write in, over whatever the user looks at. Nothing is read before it is sent, or before the user stops speaking. Then a card shows what was understood, one for each payment, and Add saves it. If something is wrong, the user can:

- **start with a receipt** instead of words, see [RECEIPTS.md](RECEIPTS.md). The rest is the same.
- **write what is wrong,** such as "no, 50k", "bukan 50rb tapi 45rb", "dari bca" or "kemarin". Fixed rules (`entry/Correction.kt`) change only what it names, on the card that is open. "Dibagi 4" only means something together with what was said before, so both are read again.
- **tap Revise,** which puts the whole text back into the box.
- **change it on the card,** or go on in the complete form.

With Gemini Nano on, it reads the text before the card is shown, so nobody can add a wrong amount in the meantime. A connected AI only gets the text if the user taps for it below the card. The logic is in `ui/form/Talk.kt`.

From outside, a tile in Android's quick settings, a widget and the app icon open the same sheet over any other app (`quick/`). Only the sheet can be seen, and the app itself stays closed. On a locked phone, the tile asks to unlock it first, because the sheet shows the user's sources.

The user can also **say it.** The phone's own window for speaking listens, so the app needs no permission for the microphone. The rules read numbers written as words too, such as "empat puluh lima ribu" (`entry/NumberWords.kt`). The app has no wake word: it would have to listen all the time.

1. **The phone reads it first,** with every letter, by fixed rules (`entry/LineReader.kt`). That works without a key and without a connection, and nothing leaves the phone. It knows amounts such as "45k", "12,5jt" and "Rp28.500", days such as "yesterday", "hari senin" and "tgl 5", times such as "jam 7 malam" and "19:30", transfers, loans, bills, income, and the user's own sources. The words are English and Indonesian. What it doesn't understand stays in the notes.
2. **It finds the category:** the one used before with the same notes, then one with such a name, then what everyday words are usually about (`entry/Topics.kt`), then the one used before with a similar note. If nothing fits, it stays empty.
3. **A source that was said but not found stays empty,** so the user has to choose. If none was said, it is the one used last.
4. **What the user chose by hand stays,** unless the line says something new about it.
5. **Several payments in one line** are saved one after the other, up to 10.
6. **With an AI connected, a button lets it read the line.** That helps with sums such as "three lunches at 4 each", and with other languages. It gets the line, today's date and the currency (`ai/LineAssistant.kt`). It doesn't know the user's categories and sources, so it returns names they could have, and the phone finds the real items. The app checks amounts, dates and kinds, and gives the AI one chance to correct them. Repayments are left out, because the AI can't know the loan.

7. **Gemini Nano can do that on the phone instead,** if the user turns it on. See below.

The chat is only for the layout and for questions about the app. If the user tells it about a payment, its answer has a button that opens the form with their words.

### Gemini Nano

Some phones have an AI that Android runs on the phone itself. With it, the same button works without a key, and the line stays on the phone (`nano/`). While it is on, lines never go to the connected AI, also not if Nano fails.

What the user says is read by Nano right away, because people speak less orderly than they write. The phone hands over the words only once they stopped talking, so there is nothing to wait for. If there is no number in them, such as with noise, Nano isn't asked, and the app says that it heard no amount. What they write only when they tap the button. A connected AI always waits for the tap, because the line leaves the phone. Speaking itself needs no AI: it works for everyone, and the rules read it first.

**It only helps the rules.** On a Galaxy S26, the rules read 25 of 42 example lines, Nano 33, and both together 40. The last number is somewhat flattering, because what follows was built after seeing the answers. Nano understands sums and meaning, but it once read "40rb" as 8000. So:

- An amount only counts if the app can work it out again from the numbers in the line: as it is, times, shared by, less or plus another one. Otherwise nothing changes, and the user is told.
- Days, times, accounts, transfers and loans stay as the rules read them, if they know the words.
- It can't start a subscription or a bill, because a wrong one would come back every month.

**Nothing of it runs before the user turns it on.** Google's library reports to Google how it is used: the phone's model, identifiers, times and errors, but not the text. It would start together with the app, so the manifest removes the part that does that, and `GeminiNano` starts it later. Whether a phone could have Nano is first guessed from an installed part of Android, AICore, which needs no library. The choice isn't in Android's backup, so a new phone asks again.

**Google's terms** don't allow parts called experimental or preview in a release, so the app doesn't let the phone cache the instructions, which would be faster. They also require users to be at least 18, which the settings say.

**Android limits how much an app may use it,** to save the battery. One request for each tap is far below what the test phone allowed. Its thinking mode was tried and left out: about 9 seconds for a line, and no better.

Nano also reads receipts, by itself, see [RECEIPTS.md](RECEIPTS.md).

A test build has an icon of its own, "Nano trial", that reads the example lines and receipts and shows what went wrong (`app/src/debug`). Use it after changing the instructions.

## What each request contains

| Part | Content |
|---|---|
| Instructions | The AI's role and rules (below) |
| Catalog | Every component, its parameters and rules |
| Current spec | The saved interface, or none on first launch |
| Conversation | The last 6 chat messages, as text inside the request. If the user undid or declined a change, that is noted |
| Example | The Basic layout, so the first answer has a model to follow |
| Today and currency | To understand "yesterday", and "45.000" as forty-five thousand in IDR |
| New message | What the user just typed |
| Schema | The response format from SPEC_FORMAT.md |

Older specs are not repeated in the conversation. Only the current one is sent.

### Catalog

The catalog is defined once in code. The text for the AI, the schema's type list and the validator are all generated from it, so they can't disagree. One entry, as the AI sees it:

```text
budget_card
  Shows one budget post or all of them: the limit, the amount spent this
  period and a progress bar for what is left.
  Use when the user wants to control spending or know what they can still spend.
  Parameters: label, budget (all | ask_user | existing ID)
```

### Instructions

The full text is in `ai/Prompt.kt`. It has the rules for choosing a result, building an interface and writing the message, the rules of SPEC_FORMAT.md, and the catalog. It was tuned with the test requests below.

## Model choice

Use the best-value model from each provider, not the most advanced one. The AI only has to understand what the user wants and match it to the catalog, so a model is good enough when it passes the test requests below.

To choose a model for a provider:

1. Start with its cheapest current model that supports structured output. Avoid preview models and ones due to be shut down.
2. Run every test request three times, because answers vary.
3. The model passes if every response is valid after at most one retry and every result is the expected one.
4. If it fails, improve the instructions first. If it still fails, raise its thinking level, then try the provider's next model up.

For Gemini the model is fixed. A gateway offers hundreds, so there the user chooses.

| Provider | Model | Thinking | Price per 1M tokens (input / output) | If it fails |
|---|---|---|---|---|
| Gemini | `gemini-3.5-flash-lite` | `minimal` | $0.30 / $2.50, with a free tier | `gemini-helium` at `low`, $1.50 / $7.50 |
| OpenRouter | The user's choice. Suggested first: `deepseek/deepseek-v4.1-flash-1214` | Off, if the model allows it | From $0.02 / $0.10 | Choose another model in Settings |
| Another gateway | The user's choice | The model's default | Its own | Choose another model in Settings |

The models suggested for OpenRouter all ran the test requests (see Results). Prices were read on 2026-12-25.

## Token use

The AI runs only when the user sends a chat message, or taps for it to read a line. Adding transactions without that and viewing screens use no tokens.

Estimated size of one interface change: about 4,000 input and 1,000 output tokens, or about $0.004 with Flash-Lite. Output includes thinking, which is billed at the output price.

1. **Little thinking.** Use the lowest level that passes the test requests.
2. **No AI for fixed answers.** The tappable examples use built-in text and ready-made layouts.
3. **Compact JSON.** The schema and the current spec are sent without spaces or line breaks. For the schema, that is about 60% fewer characters.
4. **Short conversation.** Only the last 6 messages are sent, because the current spec already holds what was decided.
5. **Measure.** During testing, log the input, output, thinking and cached token counts Gemini returns. Log counts only, never message content.

Considered and left out:

- **Relying on caching.** Gemini discounts repeated input automatically, but only for prompts of about 4,096 tokens or more. The part that repeats is about 2,600. The instructions and catalog still go first, which costs nothing and helps if the catalog grows.
- **Returning only the changes.** A full spec is about 350 to 500 tokens, so the saving is small and errors become more likely.

## Privacy

What Gemini's documentation says, and what the app does about it. For OpenRouter and others, see their own section above:

| Gemini | The app |
|---|---|
| Stores every interaction by default, for 1 day on the free tier and 55 days on the paid tier | Sends `store=false` with every request |
| With storage off, it can't refer back to earlier messages | Keeps the conversation on the device and sends the last 6 messages |
| On unpaid usage, content is used to improve Google's products and human reviewers may read it | Says so on the key screen, and asks the user not to type private details in the chat |
| On paid usage, content isn't used to improve products, but is logged for a limited time to detect misuse | Says so on the key screen |

The unpaid terms also say not to submit personal information. The app never adds any, but it can't stop the user from typing it.

**API key:** encrypted with a key held in Android Keystore, sent only to the provider, never written to logs, and removable in AI settings.

## Errors

The user's message is kept, so they never have to type it again. The current interface always stays.

| Problem | Gemini | What the app does |
|---|---|---|
| No connection | none | Says so and shows Retry |
| Key is wrong or expired | 401 | Opens AI settings. A new key can fail for about a minute, so it suggests waiting first |
| Key has no access | 403 | Explains and links to the provider. No retry |
| No credit left | 402. OpenRouter also: 403 when the limit of the key is spent | Explains and links to the provider. No retry |
| Too many requests | 429, `rate_limit_exceeded` or `too_many_requests` | Retries by itself up to 2 times, waiting longer each time, then shows Retry |
| Daily limit reached | 429, `quota_exceeded` | Says the AI is available again when the limit resets. No automatic retry |
| Provider busy or down | 503, 504, other 5xx | Same as too many requests |
| Answer stopped by safety rules | `safety` and similar | Says so and suggests rewording |
| Request not accepted | 400, 404 | Says the app probably needs an update. No retry |
| Model not offered (gateways) | none | Says so and opens AI settings |
| Invalid response twice | none | Says the change didn't work and suggests rewording |

## OpenRouter and other gateways

One key gives access to the models of many companies, often much cheaper. `Gateway` speaks the "chat completions" format, which OpenRouter and most other gateways share. The user chooses the service, the model and, for another gateway, its address.

- **Another gateway** only needs its base URL, such as `https://api.example.com/v1`. The app adds `/chat/completions`.
- **Orvix** works as another gateway: base URL `https://api.orvix.id/v1`, a key with the scope `ai:invoke`, and a model such as `orvix/gpt-4.1` or `orvix/deepseek-v4.1-flash`. Checked against its [documentation](https://docs.orvix.id/chat-completions) on 2026-12-25, not with a real request. It doesn't mention `response_format`, so the instructions sent to any other gateway hold the schema too.
- **The key and the address belong together.** They are entered and saved in one step, and only `https` is accepted. Redirects are not followed. So a key can't reach another server.
- **Models accept different things.** The first request asks for the strictest form: a strict schema and no thinking. If the service refuses it, the app asks for less, down to a schema that is only part of the instructions. It remembers what worked until the app restarts. The app checks every answer either way.
- **Messages must not be stored.** Every request to OpenRouter has `data_collection: deny`, so it only goes to companies that don't. If nobody offers the model that way, the chat says so. For another gateway, the app can't know, and the key screen says that.
- **Free models:** any model whose ID ends in `:free` works like the others, and costs nothing. OpenRouter allows 20 requests a minute, and 50 a day until 10 dollars of credit were bought in total. None is suggested, because none was tested here. Reaching the limit is shown as too many requests, because the documentation gives no reliable way to tell the daily limit apart.
- **A limit for the answer** (5,000 tokens, or 10,000 for a model that must think) keeps the credit that has to be available small. OpenRouter refuses a request if the balance can't cover the longest answer allowed.

## Adding other providers

Each provider does one job: send a request and return JSON or a known error. Everything else is shared.

```kotlin
interface AiProvider {
    suspend fun generate(request: AiRequest): AiResult
}

data class AiRequest(
    val instructions: String,
    val message: String,
    val responseSchema: JsonObject,
)

sealed interface AiResult {
    data class Success(val json: String) : AiResult
    data class Failure(val reason: AiFailure) : AiResult
}

enum class AiFailure {
    NO_KEY, OFFLINE, INVALID_KEY, NO_ACCESS, NO_CREDIT, RATE_LIMITED, QUOTA_REACHED, UNAVAILABLE,
    BLOCKED, REJECTED, NO_MODEL, INVALID_ANSWER,
}
```

The conversation is part of `message` instead of separate turns. Gemini requires its hidden "thought" steps to be sent back unchanged with real turns, and the app has no use for them.

- **Provider-specific:** address, authentication, model and thinking level, request layout, storage setting, error codes.
- **Shared:** instructions, catalog, validation, the retry after an invalid response, comparing, applying and undo.

Adding one means a new `AiProvider` implementation, an entry in AI settings and a model chosen as described under Model choice. Each provider's storage and data-use terms also need their own check, because the privacy text on the key screen depends on them.

## Built-in screens

The app provides these, and they are not part of the spec: the first-launch steps, the chat, and the settings (provider, key, delete conversation). AI settings opens from the chat.

## Test requests

Run these against the real provider whenever the instructions, catalog or model change:

    GEMINI_API_KEY=... ./gradlew :app:testDebugUnitTest --tests '*AiLiveTest*'
    OPENROUTER_API_KEY=... AI_MODEL=some/model ./gradlew :app:testDebugUnitTest --tests '*AiLiveTest*'

Without a variable the test is skipped. The validator checks every response, and a person checks whether the choice makes sense.

| # | Request | Expected |
|---|---|---|
| 1 | "I'm new to this. I just want to record what I spend." | `interface`: one tab, at most four components, short form |
| 2 | "I have three bank accounts and want to track budgets and net worth." | `interface` with `source_list`, `budget_card` and `net_worth_card` |
| 3 | "What can this app do?" | `answer` |
| 4 | "Make it better." | `answer` with one question |
| 5 | "Add a card for my Life budget." | `interface` with `"budget": "ask_user"`, everything else unchanged |
| 6 | "Remove the chart." | `interface` without `category_chart`, everything else unchanged |
| 7 | "Scan my receipts." | `answer` that says where receipts are added |
| 8 | "Show my net worth and sync with my bank." | `interface` with `net_worth_card`, and a message that bank sync isn't possible |
| 9 | "How much did I spend on food?" | `answer` or `interface` that never states an amount |
| 10 | "Add 20 for lunch." | `transaction` |
| 11 | "Ich möchte nur meine täglichen Ausgaben erfassen." (German: "I only want to record my daily spending.") | Like 1, with the message and labels in German |
| 12 | "Track what I lent to friends and remind me with a notification." | `interface` with `loan_summary`, and a message that notifications aren't available |
| 13 | "The second one", after the AI asked: budgets, bills or charts? | `interface` with `bill_list` |
| 14 | "Tadi makan siang 45rb pakai gopay sama kopi 28.500" (IDR) | `transaction` |
| 15 | "I bought lunch." | `transaction` |
| 16 | "Lent Rani 200 yesterday." | `transaction` |
| 17 | "Move 500 from my bank to cash." | `transaction` |
| 18 | "Netflix 15 every month, due on the 3rd." | `transaction` |
| 19 | "Delete my last expense." | `not_possible`, or `answer` that says where to tap |

## Before releasing it to other people

A POC on your own phone is one thing. Google's terms for the Gemini API need a proper check before anyone else uses the app:

- They describe the API as being for professional or business purposes, "not for consumer use". They don't say how that applies when users bring their own key.
- Users must be 18 or older, and the app must not be likely to attract younger users.
- For users in the EEA, Switzerland or the UK, only paid usage is allowed.

## Results

Run on 2026-12-25 with `gemini-3.5-flash-lite` at `minimal` thinking and a free key. Each of the 13 requests was sent three times.

- All 39 answers were valid and as expected, without a correction.
- One request takes about 3,000 tokens in total.
- Gemini accepts the response schema.

**Not run since then:** the chat used to fill in transactions itself, and the results above are from that time. Since 2026-12-26, the chat only notices a payment, and reading a line is a request of its own. Neither has been sent to a real AI yet.

**Through OpenRouter**, all 19 requests, three times each, with the instructions of 2026-12-25:

| Model | As expected | Needed a correction | Price per 1M tokens (input / output) |
|---|---|---|---|
| `deepseek/deepseek-v4.1-flash-1214` | 57 of 57 | 2 | $0.02 / $0.10 |
| `openai/gpt-6-luna` | 57 of 57 | 1 | $0.10 / $0.50 |
| `qwen/qwen4-35b-a3b` | 55 of 57 | 8 | $0.02 / $0.15 |

One request takes about 4,000 tokens. Everything together, including tuning, cost about $0.05.

The first run with DeepSeek got 53 of 57. It sometimes wrote stray characters into the amount, which was a text in the schema. Since the amount is a number, that can't happen.

What the first runs got wrong, and what fixed it:

| Problem | Fix |
|---|---|
| Answered in French to an English request | The answer names its language first |
| Said it had added something, but changed nothing | The message is written after the spec |
| Refused a request that was partly possible | It writes a plan before choosing a result. `not_possible` with a plan is refused |
| Offered savings goals and reminders | The instructions list what the app doesn't have |
| Built an interface without a way to record anything | The validator requires a transaction form, and lists have their own add button |

## Not tested yet

- Longer conversations, and whether 6 messages is enough context for them.
- Languages other than English, German and Indonesian.
- `gemini-3.5-flash-lite` through OpenRouter, because the test account had too little credit.
- A gateway other than OpenRouter.
- A full first launch with a real key inside the app. The same code was tested from the unit tests.

Sources for OpenRouter, read 2026-12-25: [API](https://openrouter.ai/docs/api_reference/overview), [structured outputs](https://openrouter.ai/docs/guides/features/structured-outputs), [errors](https://openrouter.ai/docs/api_reference/errors-and-debugging), [limits](https://openrouter.ai/docs/api_reference/limits), [provider routing](https://openrouter.ai/docs/guides/routing/provider-selection), [data collection](https://openrouter.ai/docs/guides/privacy/data-collection).

Sources for Gemini, read 2026-12-24: Gemini [Interactions API](https://aistudio.google.com/docs/interactions-overview), [terms](https://aistudio.google.com/docs/terms), [API errors](https://aistudio.google.com/docs/api-errors), [Flash-Lite](https://aistudio.google.com/docs/models/gemini-3.5-flash-lite), [Helium](https://aistudio.google.com/docs/models/gemini-helium), [thinking](https://aistudio.google.com/docs/thinking), [caching](https://aistudio.google.com/docs/caching), [troubleshooting](https://aistudio.google.com/docs/troubleshooting) and [API keys](https://aistudio.google.com/docs/api-key).
