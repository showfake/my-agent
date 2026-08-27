# Hello Tool Example

This example is intentionally kept under `docs/plugins` so it is not loaded by the application.
Copy it into `plugins/community/hello-tool`, add a compiled `plugin.jar`, and restart My Agent.

The Java plugin should implement `com.myagent.myagent.plugin.MyAgentPlugin` and register tools from
`initialize`.
