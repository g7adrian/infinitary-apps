import type { Core } from "@core/index";

/**
 * The computer-only controls: a stopped browser's strip, drawn on the face only, over a Settings choice
 * drawn on both sides.
 */
export function raiseComputerChoicesCard(core: Core, body: string) {
  const { number } = JSON.parse(body) as { number?: unknown };
  if (typeof number !== "number") throw new Error("A computer-only card needs its number");
  const title = `Watch the tide page ${number}`;
  const id = core.services.supervisor.addFirstmateCard({
    id: `phone-computer-choices-${number}`,
    title,
    holdsPlace: true,
    body: "<p>The tide page opens on your computer.</p>",
    attachment: {
      kind: "browser",
      label: "Open browser",
      taskId: "phone-tide-page",
      session: "phone-tide-session",
      generation: 1,
    },
    actions: [
      { id: "keep", label: "Keep waiting", default: true },
      { id: "settings", label: "Open Settings", effect: { kind: "open", target: "settings" } },
    ],
  });
  // A card turns to its thread only once the thread holds a line.
  core.services.supervisor.cards.addMessage(id, "firstmate", "The tide page is ready.");
  return { title };
}

/** A thread line on a card already up, so a journey can turn it over. */
export function addCardLine(core: Core, body: string) {
  const { title } = JSON.parse(body) as { title?: unknown };
  const { cards } = core.services.supervisor;
  const card = cards.snapshot().find((one) => one.title === title);
  if (!card) throw new Error(`No card is titled ${String(title)}`);
  cards.addMessage(card.id, "firstmate", "This one waits for you.");
  return { ok: true };
}
