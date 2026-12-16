import { join } from "node:path";
import { keptPagesIn } from "@core/browser/keptPages";
import type { HostCapabilities } from "@core/host";
import type { Core } from "@core/index";
import { appPathsFor } from "@core/paths";
import { seedTask } from "@core/tasks/seedTask";

/** A host that can keep task browsers, so a task's stopped one is read; it never opens a page. */
export const unopenedBrowser: HostCapabilities["browser"] = {
  open: async () => {
    throw new Error("The phone test home never opens a task browser");
  },
};

/** The stopped browser a card's strip names, as a restart leaves it kept in its task's folder. */
function keepStoppedTideBrowser(core: Core, userData: string) {
  const id = "phone-tide-page";
  if (core.services.tasks.get(id)) return;
  keptPagesIn((task) => join(appPathsFor(userData).crewmatesDir, task)).write(id, {
    fact: {
      state: "stopped",
      stopped: "gone",
      quit: true,
      at: Date.now(),
      url: "https://tides.example.com/",
      site: "tides.example.com",
      session: "phone-tide-session",
      generation: 1,
    },
  });
  // Seeded after the record: the home reads a changed task's browser at once, and only once.
  seedTask(core.services.tasks, { id, title: "Watch the tide page", status: "idle" });
}

/**
 * The computer-only controls: a stopped browser's strip, drawn on the face only, over a Settings choice
 * drawn on both sides.
 */
export function raiseComputerChoicesCard(core: Core, userData: string, body: string) {
  const { number } = JSON.parse(body) as { number?: unknown };
  if (typeof number !== "number") throw new Error("A computer-only card needs its number");
  const title = `Watch the tide page ${number}`;
  keepStoppedTideBrowser(core, userData);
  // The second card's body is long, so its pinned choices answer while the body's end is below the fold.
  const tides = "<p>The evening tide turns at the outer marker.</p>".repeat(number === 2 ? 30 : 0);
  const id = core.services.supervisor.addFirstmateCard({
    id: `phone-computer-choices-${number}`,
    title,
    holdsPlace: true,
    body: `<p>The tide page opens on your computer.</p>${tides}`,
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
