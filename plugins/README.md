# My Agent Plugins

My Agent loads plugins from this directory at application startup. Restart the app after adding,
removing, or changing a plugin.

## Layout

```text
plugins/
  community/
    my-plugin/
      plugin.json
      plugin.jar
      lib/
      skills/
      config/
```

The loader scans both `plugins/*` and `plugins/*/*` for directories containing `plugin.json`.

## Manifest

```json
{
  "id": "hello-tool",
  "name": "Hello Tool",
  "version": "1.0.0",
  "apiVersion": "1",
  "description": "Example plugin.",
  "mainClass": "com.example.HelloPlugin",
  "entry": {
    "type": "java"
  },
  "capabilities": ["tool", "skill"],
  "permissions": {
    "network": [],
    "filesystem": [],
    "shell": false,
    "mcp": false,
    "ui": false
  },
  "agentscope": {
    "skillsDir": "skills",
    "toolGroups": ["hello"],
    "defaultEnabled": true
  }
}
```

## Plugin Types

- Skill-only: provide `plugin.json` and Markdown files in `skills/`; omit `mainClass` and set
  `entry.type` to `skill`.
- Java tool: provide `plugin.jar`; implement `com.myagent.myagent.plugin.MyAgentPlugin`; register
  AgentScope `@Tool` POJOs or `AgentTool` instances from `initialize`.
- MCP/external process: reserve `entry.type` as `mcp` and declare `permissions.mcp=true`. Runtime
  MCP activation depends on the matching AgentScope MCP dependency being available.

Plugin code is treated as local trusted code, but manifests must declare permissions so AI-built
plugins remain reviewable.
