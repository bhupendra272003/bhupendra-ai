# VYRON AI architecture

The first release is a modular monolith with a loopback-only FastAPI service. UI, agents, voice, vision, and OS adapters are added as separate modules behind stable interfaces. Local execution is the default; cloud execution requires explicit policy permission. Runtime state is local SQLite. No arbitrary shell execution is present in milestone 1.

## VyronOS boundary

VYRON AI is a separate repository and process. Later integration will use a versioned localhost API and a dedicated Linux user service. It must not modify VyronOS boot, desktop, packages, or system configuration as part of VYRON AI development.
