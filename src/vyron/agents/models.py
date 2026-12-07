from __future__ import annotations

from typing import Literal

from pydantic import BaseModel, Field, model_validator

AgentRole = Literal["research", "analysis", "coding", "writing", "review"]


class WorkflowStep(BaseModel):
    id: str = Field(pattern=r"^[a-z][a-z0-9_-]{0,39}$")
    title: str = Field(min_length=3, max_length=120)
    description: str = Field(min_length=1, max_length=2000)
    agent: AgentRole
    depends_on: list[str] = Field(default_factory=list, max_length=10)


class WorkflowPlan(BaseModel):
    title: str = Field(min_length=3, max_length=160)
    objective: str = Field(min_length=5, max_length=2000)
    steps: list[WorkflowStep] = Field(min_length=1, max_length=10)

    @model_validator(mode="after")
    def validate_graph(self) -> "WorkflowPlan":
        ids = [step.id for step in self.steps]
        if len(ids) != len(set(ids)):
            raise ValueError("Step IDs must be unique.")
        known = set(ids)
        graph: dict[str, list[str]] = {}
        for step in self.steps:
            if step.id in step.depends_on:
                raise ValueError("A step cannot depend on itself.")
            unknown = set(step.depends_on) - known
            if unknown:
                raise ValueError(f"Unknown dependencies for {step.id}: {', '.join(sorted(unknown))}")
            graph[step.id] = step.depends_on
        visiting: set[str] = set()
        visited: set[str] = set()

        def visit(node: str) -> None:
            if node in visiting:
                raise ValueError("Workflow dependencies must not contain cycles.")
            if node in visited:
                return
            visiting.add(node)
            for dependency in graph[node]:
                visit(dependency)
            visiting.remove(node)
            visited.add(node)

        for node in ids:
            visit(node)
        return self


class WorkflowApproval(BaseModel):
    approved: bool = False


class StepResult(BaseModel):
    result: str = Field(min_length=1, max_length=8000)
