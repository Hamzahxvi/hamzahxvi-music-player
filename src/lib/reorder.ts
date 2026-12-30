export interface DragIndicatorState {
  group: string;
  fromIndex: number;
  insertIndex: number;
  label: string;
  x: number;
  y: number;
}

export function reorderByInsertion<T>(
  items: T[],
  fromIndex: number,
  insertIndex: number
): T[] {
  if (
    fromIndex < 0 ||
    fromIndex >= items.length ||
    insertIndex < 0 ||
    insertIndex > items.length ||
    insertIndex === fromIndex ||
    insertIndex === fromIndex + 1
  ) {
    return items;
  }

  const next = [...items];
  const [moved] = next.splice(fromIndex, 1);
  const adjustedTarget = insertIndex > fromIndex ? insertIndex - 1 : insertIndex;
  next.splice(adjustedTarget, 0, moved);
  return next;
}

interface StartPointerDragOptions {
  event: React.PointerEvent;
  group: string;
  fromIndex: number;
  itemCount: number;
  label: string;
  scrollContainer?: HTMLElement | null;
  onUpdate: (state: DragIndicatorState | null) => void;
  onCommit: (fromIndex: number, insertIndex: number) => void;
}

export function startPointerReorder({
  event,
  group,
  fromIndex,
  itemCount,
  label,
  scrollContainer,
  onUpdate,
  onCommit,
}: StartPointerDragOptions): void {
  // Primary mouse button only; ignore clicks on interactive controls
  if (event.button !== 0) return;
  const target = event.target as HTMLElement | null;
  if (target?.closest("button, input, textarea, select, a")) return;

  const startX = event.clientX;
  const startY = event.clientY;
  let started = false;
  let currentInsert = fromIndex;
  let lastClientY = startY;
  let autoScrollRaf: number | null = null;

  const computeInsertIndex = (clientY: number): number => {
    const nodes = Array.from(
      document.querySelectorAll<HTMLElement>(`[data-drag-group="${group}"]`)
    );
    if (nodes.length === 0) return fromIndex;

    const entries = nodes
      .map((el) => ({
        index: Number(el.dataset.dragIndex),
        rect: el.getBoundingClientRect(),
      }))
      .filter((e) => Number.isFinite(e.index))
      .sort((a, b) => a.index - b.index);

    if (entries.length === 0) return fromIndex;

    for (const entry of entries) {
      const mid = entry.rect.top + entry.rect.height / 2;
      if (clientY < mid) {
        return entry.index;
      }
    }

    const last = entries[entries.length - 1];
    return Math.min(itemCount, last.index + 1);
  };

  let lastScrollFrame = 0;
  const FRAME_INTERVAL_MS = 1000 / 60;

  const stepAutoScroll = (now: number) => {
    if (!started || !scrollContainer) {
      autoScrollRaf = null;
      return;
    }
    if (now - lastScrollFrame >= FRAME_INTERVAL_MS) {
      lastScrollFrame = now;
      const rect = scrollContainer.getBoundingClientRect();
      const edge = 42;
      let delta = 0;
      if (lastClientY < rect.top + edge) {
        delta = -Math.max(4, Math.round(((rect.top + edge - lastClientY) / edge) * 14));
      } else if (lastClientY > rect.bottom - edge) {
        delta = Math.max(4, Math.round(((lastClientY - (rect.bottom - edge)) / edge) * 14));
      }
      if (delta !== 0) {
        scrollContainer.scrollTop += delta;
        currentInsert = computeInsertIndex(lastClientY);
      }
    }
    autoScrollRaf = window.requestAnimationFrame(stepAutoScroll);
  };

  const onMove = (e: PointerEvent) => {
    lastClientY = e.clientY;
    if (!started) {
      if (Math.hypot(e.clientX - startX, e.clientY - startY) < 6) {
        return;
      }
      started = true;
      document.body.style.cursor = "grabbing";
      if (scrollContainer) {
        autoScrollRaf = window.requestAnimationFrame(stepAutoScroll);
      }
    }

    currentInsert = computeInsertIndex(e.clientY);
    onUpdate({
      group,
      fromIndex,
      insertIndex: currentInsert,
      label,
      x: e.clientX,
      y: e.clientY,
    });
  };

  const cleanup = () => {
    window.removeEventListener("pointermove", onMove);
    window.removeEventListener("pointerup", onUp);
    window.removeEventListener("pointercancel", onCancel);
    if (autoScrollRaf !== null) {
      window.cancelAnimationFrame(autoScrollRaf);
      autoScrollRaf = null;
    }
    document.body.style.cursor = "";
    onUpdate(null);
  };

  const onUp = () => {
    const didDrag = started;
    const finalInsert = currentInsert;
    cleanup();
    if (didDrag) {
      // Suppress accidental click right after dropping
      const swallowClick = (ev: MouseEvent) => {
        ev.stopPropagation();
        ev.preventDefault();
      };
      window.addEventListener("click", swallowClick, { capture: true, once: true });
      window.setTimeout(
        () => window.removeEventListener("click", swallowClick, { capture: true }),
        50
      );

      if (finalInsert !== fromIndex && finalInsert !== fromIndex + 1) {
        onCommit(fromIndex, finalInsert);
      }
    }
  };

  const onCancel = () => {
    cleanup();
  };

  window.addEventListener("pointermove", onMove);
  window.addEventListener("pointerup", onUp);
  window.addEventListener("pointercancel", onCancel);
}
