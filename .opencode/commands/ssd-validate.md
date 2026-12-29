---
description: SDD · Valida la spec RF por RF (tests + android-mcp)
agent: build
model: github-copilot/grok-4.7
---

Recorre specs/$1/spec.md requisito por requisito. Para cada RF indica qué test lo cubre y el resultado de ejecutarlo con ./gradlew test.
Los RF de interfaz que no se puedan testear con gradlew test, verifícalos con el MCP de android-mcp.
Si algún RF no está cubierto o falla, dilo claramente. NO arregles nada todavía.
Después comprueba los criterios de finalización y dame un veredicto: ¿la spec está cumplida?
