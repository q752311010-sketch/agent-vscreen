# Muse tunnel merge (M1)

Single-repo structure: this Agent-VScreen fork is the main repo and base
app. The Muse tunnel user-input layer lives in
`app/src/main/java/com/jj/musechat/` (chat, local commands, skill
library, WeChat flows, relay polling). Brand, package name and icons
stay with the base app; only functionality migrated.

- Internal direct link: chat commands call the in-process execution
  core (`ApiServer.exec`); no loopback HTTP, no token to fill.
  External HTTP/MCP entry points remain for other agents.
- Safety rules kept: calls on the main screen only; payment, transfer
  and red packets never go to the virtual screen and need main-screen
  confirmation; root backend stays off by default.
- Private data: the WeChat contact index and skill library are
  imported on-device only (`ImportActivity`) and never committed.
  `app/src/main/assets/contacts.txt` is an empty placeholder.
- Daily/dynamic command sets: `commands.md`, `dynamic-commands.md`.
- The old muse-chat-android repo is to be archived read-only pointing
  here once JJ is online to approve the push.
