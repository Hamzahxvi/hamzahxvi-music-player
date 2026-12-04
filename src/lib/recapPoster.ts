import { getCoverUrl } from "./api";
import {
  formatListeningTime,
  formatListensCount,
  type AnalyticsPeriod,
  type ListeningSummary,
  type RankedTrackStat,
} from "./analytics";

export type RecapCardKind = "top_songs" | "top_artists" | "summary";

export const RECAP_CARD_OPTIONS: Array<{ id: RecapCardKind; label: string }> = [
  { id: "top_songs", label: "My Top Songs" },
  { id: "top_artists", label: "My Top Artists" },
  { id: "summary", label: "Summary" },
];

async function loadImg(url: string): Promise<HTMLImageElement | null> {
  try {
    const resp = await fetch(url);
    if (resp.ok) {
      const blob = await resp.blob();
      const objUrl = URL.createObjectURL(blob);
      const decoded = await new Promise<HTMLImageElement | null>((resolve) => {
        const img = new Image();
        img.onload = () => {
          URL.revokeObjectURL(objUrl);
          resolve(img);
        };
        img.onerror = () => {
          URL.revokeObjectURL(objUrl);
          resolve(null);
        };
        img.src = objUrl;
      });
      if (decoded) return decoded;
    }
  } catch {
    // fallback
  }
  return new Promise((resolve) => {
    const img = new Image();
    img.crossOrigin = "anonymous";
    img.onload = () => resolve(img);
    img.onerror = () => resolve(null);
    img.src = url;
  });
}

function drawCoverImage(
  ctx: CanvasRenderingContext2D,
  img: HTMLImageElement,
  dx: number,
  dy: number,
  dw: number,
  dh: number
) {
  const sw = img.naturalWidth || img.width;
  const sh = img.naturalHeight || img.height;
  if (!sw || !sh) return;
  const side = Math.min(sw, sh);
  const sx = (sw - side) / 2;
  const sy = (sh - side) / 2;
  ctx.drawImage(img, sx, sy, side, side, dx, dy, dw, dh);
}

function drawRoundedRect(
  ctx: CanvasRenderingContext2D,
  x: number,
  y: number,
  w: number,
  h: number,
  r: number
) {
  ctx.beginPath();
  ctx.moveTo(x + r, y);
  ctx.arcTo(x + w, y, x + w, y + h, r);
  ctx.arcTo(x + w, y + h, x, y + h, r);
  ctx.arcTo(x, y + h, x, y, r);
  ctx.arcTo(x, y, x + w, y, r);
  ctx.closePath();
}

function truncateText(
  ctx: CanvasRenderingContext2D,
  text: string,
  maxWidth: number
): string {
  if (ctx.measureText(text).width <= maxWidth) return text;
  let s = text;
  while (s.length > 1 && ctx.measureText(s + "…").width > maxWidth) {
    s = s.slice(0, -1);
  }
  return s + "…";
}

function wrapTextTwoLines(
  ctx: CanvasRenderingContext2D,
  text: string,
  maxWidth: number
): string[] {
  if (ctx.measureText(text).width <= maxWidth) return [text];
  const words = text.split(/\s+/);
  if (words.length <= 1) return [truncateText(ctx, text, maxWidth)];
  let line1 = "";
  let idx = 0;
  while (idx < words.length) {
    const next = line1 ? `${line1} ${words[idx]}` : words[idx];
    if (ctx.measureText(next).width <= maxWidth) {
      line1 = next;
      idx++;
    } else {
      break;
    }
  }
  if (!line1) {
    return [truncateText(ctx, text, maxWidth)];
  }
  const rest = words.slice(idx).join(" ");
  return [line1, truncateText(ctx, rest, maxWidth)];
}

async function drawWatermarkFooter(
  ctx: CanvasRenderingContext2D,
  w: number,
  h: number,
  accent: string,
  border: string
) {
  const logoImg = await loadImg("/logo.png");
  const pad = 72;
  const footY = h - 78;

  if (logoImg) {
    ctx.save();
    drawRoundedRect(ctx, pad, footY - 46, 56, 56, 14);
    ctx.clip();
    ctx.drawImage(logoImg, pad, footY - 46, 56, 56);
    ctx.restore();
    ctx.strokeStyle = border;
    ctx.lineWidth = 2;
    drawRoundedRect(ctx, pad, footY - 46, 56, 56, 14);
    ctx.stroke();
  }

  ctx.fillStyle = accent;
  ctx.font = 'bold 24px Manrope, "Segoe UI", sans-serif';
  ctx.textAlign = "right";
  ctx.fillText("HAMZAHXVI MUSIC PLAYER", w - pad, footY - 10);
  ctx.textAlign = "left";
}

function drawTopEditorialAura(ctx: CanvasRenderingContext2D, w: number) {
  // Subtle Old Money heritage ribbon glow at the top edge
  const g1 = ctx.createRadialGradient(w * 0.22, 40, 20, w * 0.22, 60, 480);
  g1.addColorStop(0, "rgba(214, 199, 174, 0.22)");
  g1.addColorStop(0.5, "rgba(47, 89, 71, 0.14)");
  g1.addColorStop(1, "rgba(0, 0, 0, 0)");
  ctx.fillStyle = g1;
  ctx.fillRect(0, 0, w, 520);

  const g2 = ctx.createRadialGradient(w * 0.82, 80, 10, w * 0.82, 80, 420);
  g2.addColorStop(0, "rgba(107, 39, 55, 0.20)");
  g2.addColorStop(0.55, "rgba(38, 59, 89, 0.14)");
  g2.addColorStop(1, "rgba(0, 0, 0, 0)");
  ctx.fillStyle = g2;
  ctx.fillRect(0, 0, w, 520);
}

export async function renderRecapCardBlob(
  kind: RecapCardKind,
  summary: ListeningSummary,
  displayTracks: RankedTrackStat[],
  period: AnalyticsPeriod
): Promise<Blob> {
  const cs = getComputedStyle(document.documentElement);
  const bg = cs.getPropertyValue("--color-slate-950").trim() || "#000000";
  const card = cs.getPropertyValue("--color-slate-900").trim() || "#121212";
  const border = cs.getPropertyValue("--color-slate-800").trim() || "#242422";
  const t1 = cs.getPropertyValue("--color-slate-100").trim() || "#f5f5f2";
  const t3 = cs.getPropertyValue("--color-slate-300").trim() || "#c4c4be";
  const t4 = cs.getPropertyValue("--color-slate-400").trim() || "#a8a49b";
  const accent = cs.getPropertyValue("--color-teal-400").trim() || "#d6c7ae";

  const w = 1080;
  const h = 1920;
  const canvas = document.createElement("canvas");
  canvas.width = w;
  canvas.height = h;
  const ctx = canvas.getContext("2d")!;

  ctx.fillStyle = bg;
  ctx.fillRect(0, 0, w, h);
  drawTopEditorialAura(ctx, w);

  const periodLabel = period === "week" ? "WEEKLY RECAP" : "MONTHLY RECAP";

  if (kind === "top_songs") {
    // ── CARD 1: MY TOP SONGS ──
    ctx.fillStyle = accent;
    ctx.font = 'bold 26px Manrope, "Segoe UI", sans-serif';
    ctx.textAlign = "center";
    ctx.fillText(periodLabel, w / 2, 165);

    ctx.fillStyle = t1;
    ctx.font = 'bold 68px Manrope, "Segoe UI", sans-serif';
    ctx.fillText("My Top Songs", w / 2, 250);
    ctx.textAlign = "left";

    const top5 = displayTracks.slice(0, 5);
    const padX = 76;
    let y = 335;

    for (let i = 0; i < top5.length; i++) {
      const item = top5[i];
      const artSize = i === 0 ? 228 : 196;
      const rowH = artSize + 36;

      // Subtle elevated row backdrop
      drawRoundedRect(ctx, padX, y, w - padX * 2, rowH, 24);
      ctx.fillStyle = card;
      ctx.fill();
      ctx.strokeStyle = i === 0 ? accent : border;
      ctx.lineWidth = i === 0 ? 2.5 : 1.5;
      ctx.stroke();

      // Rank number
      ctx.fillStyle = i === 0 ? accent : t4;
      ctx.font = `bold ${i === 0 ? 52 : 42}px Manrope, "Segoe UI", sans-serif`;
      ctx.textAlign = "center";
      ctx.fillText(`${i + 1}`, padX + 46, y + rowH / 2 + 16);
      ctx.textAlign = "left";

      // Square cover artwork
      const artX = padX + 94;
      const artY = y + 18;
      const coverUrl = getCoverUrl(item.track.coverHash);
      const img = coverUrl ? await loadImg(coverUrl) : null;
      ctx.save();
      drawRoundedRect(ctx, artX, artY, artSize, artSize, 16);
      ctx.clip();
      ctx.fillStyle = bg;
      ctx.fillRect(artX, artY, artSize, artSize);
      if (img) drawCoverImage(ctx, img, artX, artY, artSize, artSize);
      ctx.restore();

      // Title, Artist, Minutes
      const textX = artX + artSize + 32;
      const maxTextW = w - padX - 28 - textX;
      ctx.fillStyle = t1;
      ctx.font = `bold ${i === 0 ? 40 : 34}px Manrope, "Segoe UI", sans-serif`;
      ctx.fillText(
        truncateText(ctx, item.track.title, maxTextW),
        textX,
        y + rowH / 2 - 12
      );

      ctx.fillStyle = t4;
      ctx.font = '28px Manrope, "Segoe UI", sans-serif';
      ctx.fillText(
        truncateText(ctx, item.track.artist, maxTextW),
        textX,
        y + rowH / 2 + 32
      );

      if (item.plays > 0) {
        ctx.fillStyle = accent;
        ctx.font = 'bold 23px Manrope, "Segoe UI", sans-serif';
        ctx.fillText(formatListensCount(item.plays), textX, y + rowH / 2 + 70);
      }

      y += rowH + 24;
    }
  } else if (kind === "top_artists") {
    // ── CARD 2: MY TOP ARTISTS ──
    ctx.fillStyle = accent;
    ctx.font = 'bold 26px Manrope, "Segoe UI", sans-serif';
    ctx.textAlign = "center";
    ctx.fillText(periodLabel, w / 2, 145);

    ctx.fillStyle = t1;
    ctx.font = 'bold 68px Manrope, "Segoe UI", sans-serif';
    ctx.fillText("My Top Artists", w / 2, 230);
    ctx.textAlign = "left";

    const artists = summary.topArtists.slice(0, 5);
    const cardAccents = ["#D6C7AE", "#9E9173", "#2F5947", "#263B59", "#6B2737"];

    const drawArtistBadgeCard = async (
      idx: number,
      x: number,
      y: number,
      cw: number,
      ch: number
    ) => {
      const a = artists[idx];
      if (!a) return;

      drawRoundedRect(ctx, x, y, cw, ch, 30);
      const grad = ctx.createLinearGradient(x, y, x, y + ch);
      grad.addColorStop(0, card);
      grad.addColorStop(1, bg);
      ctx.fillStyle = grad;
      ctx.fill();
      ctx.strokeStyle = cardAccents[idx % cardAccents.length];
      ctx.lineWidth = 2.5;
      ctx.stroke();

      ctx.save();
      drawRoundedRect(ctx, x, y, cw, ch, 30);
      ctx.clip();

      // Top accent ribbon
      ctx.fillStyle = cardAccents[idx % cardAccents.length];
      ctx.fillRect(x, y, cw, 10);

      // Circular artist/cover image
      const diam = Math.min(cw - 64, ch * 0.5);
      const cx = x + cw / 2;
      const cy = y + 38 + diam / 2;
      const cUrl = getCoverUrl(a.coverHash);
      const img = cUrl ? await loadImg(cUrl) : null;
      ctx.save();
      ctx.beginPath();
      ctx.arc(cx, cy, diam / 2, 0, Math.PI * 2);
      ctx.closePath();
      ctx.clip();
      ctx.fillStyle = bg;
      ctx.fillRect(cx - diam / 2, cy - diam / 2, diam, diam);
      if (img) drawCoverImage(ctx, img, cx - diam / 2, cy - diam / 2, diam, diam);
      ctx.restore();
      ctx.beginPath();
      ctx.arc(cx, cy, diam / 2, 0, Math.PI * 2);
      ctx.strokeStyle = border;
      ctx.lineWidth = 3;
      ctx.stroke();

      // Rank pill
      const textTop = cy + diam / 2 + 40;
      ctx.fillStyle = accent;
      ctx.font = `bold ${cw > 340 ? 22 : 19}px Manrope, "Segoe UI", sans-serif`;
      ctx.fillText(`#0${idx + 1} TOP ARTIST`, x + 26, textTop);

      // Artist Name
      ctx.fillStyle = t1;
      ctx.font = `bold ${cw > 340 ? 38 : 29}px Manrope, "Segoe UI", sans-serif`;
      ctx.fillText(truncateText(ctx, a.artist, cw - 52), x + 26, textTop + 44);

      // Minutes stat
      ctx.fillStyle = t4;
      ctx.font = `${cw > 340 ? 24 : 20}px Manrope, "Segoe UI", sans-serif`;
      ctx.fillText(
        a.minutes > 0 ? `${a.minutes} min listened` : "Featured Artist",
        x + 26,
        y + ch - 28
      );

      ctx.restore();
    };

    // Row 1: Top 2 larger cards
    const padX = 72;
    const row1Gap = 28;
    const row1W = (w - padX * 2 - row1Gap) / 2;
    const row1H = 470;
    await drawArtistBadgeCard(0, padX, 290, row1W, row1H);
    await drawArtistBadgeCard(1, padX + row1W + row1Gap, 290, row1W, row1H);

    // Row 2: #3, #4, #5 cards
    const row2Gap = 20;
    const row2W = (w - padX * 2 - row2Gap * 2) / 3;
    const row2H = 400;
    const row2Y = 290 + row1H + 26;
    await drawArtistBadgeCard(2, padX, row2Y, row2W, row2H);
    await drawArtistBadgeCard(3, padX + row2W + row2Gap, row2Y, row2W, row2H);
    await drawArtistBadgeCard(4, padX + (row2W + row2Gap) * 2, row2Y, row2W, row2H);

    // Ranked 1..5 list below cards
    let listY = row2Y + row2H + 86;
    for (let i = 0; i < artists.length; i++) {
      ctx.fillStyle = t4;
      ctx.font = 'bold 34px Manrope, "Segoe UI", sans-serif';
      ctx.fillText(`${i + 1}`, 290, listY);

      ctx.fillStyle = i === 0 ? accent : t1;
      ctx.font = 'bold 36px Manrope, "Segoe UI", sans-serif';
      ctx.fillText(truncateText(ctx, artists[i].artist, 520), 348, listY);
      listY += 66;
    }
  } else {
    // ── CARD 3: SUMMARY (Spotify Wrapped-style all-in-one poster) ──
    const padX = 80;
    const heroSize = 680;
    const heroX = (w - heroSize) / 2;
    const heroY = 130;

    // Hero cover of #1 top artist/track
    const heroCoverHash =
      summary.topArtists[0]?.coverHash ?? displayTracks[0]?.track.coverHash ?? null;
    const heroUrl = getCoverUrl(heroCoverHash);
    const heroImg = heroUrl ? await loadImg(heroUrl) : null;

    ctx.save();
    drawRoundedRect(ctx, heroX, heroY, heroSize, heroSize, 36);
    ctx.clip();
    ctx.fillStyle = card;
    ctx.fillRect(heroX, heroY, heroSize, heroSize);
    if (heroImg) drawCoverImage(ctx, heroImg, heroX, heroY, heroSize, heroSize);
    ctx.restore();
    ctx.strokeStyle = accent;
    ctx.lineWidth = 3;
    drawRoundedRect(ctx, heroX, heroY, heroSize, heroSize, 36);
    ctx.stroke();

    // Subtle period badge
    ctx.fillStyle = accent;
    ctx.font = 'bold 24px Manrope, "Segoe UI", sans-serif';
    ctx.textAlign = "center";
    ctx.fillText(`LISTENING SUMMARY  ·  ${periodLabel}`, w / 2, heroY + heroSize + 64);
    ctx.textAlign = "left";

    // Two-column Top Artists & Top Songs
    const colTop = heroY + heroSize + 140;
    const leftX = padX;
    const rightX = w / 2 + 24;
    const colMaxW = w / 2 - padX - 36;

    ctx.fillStyle = t4;
    ctx.font = '28px Manrope, "Segoe UI", sans-serif';
    ctx.fillText("Top Artists", leftX, colTop);
    ctx.fillText("Top Songs", rightX, colTop);

    const artists5 = summary.topArtists.slice(0, 5);
    const songs5 = displayTracks.slice(0, 5);

    for (let i = 0; i < 5; i++) {
      const rowY = colTop + 62 + i * 62;
      if (artists5[i]) {
        ctx.fillStyle = accent;
        ctx.font = 'bold 34px Manrope, "Segoe UI", sans-serif';
        ctx.fillText(`${i + 1}`, leftX, rowY);
        ctx.fillStyle = t1;
        ctx.fillText(
          truncateText(ctx, artists5[i].artist, colMaxW - 44),
          leftX + 42,
          rowY
        );
      }
      if (songs5[i]) {
        ctx.fillStyle = accent;
        ctx.font = 'bold 34px Manrope, "Segoe UI", sans-serif';
        ctx.fillText(`${i + 1}`, rightX, rowY);
        ctx.fillStyle = t1;
        ctx.fillText(
          truncateText(ctx, songs5[i].track.title, colMaxW - 44),
          rightX + 42,
          rowY
        );
      }
    }

    // Bottom Metrics: Time Listened & Top Genre
    const metricsY = colTop + 430;
    ctx.fillStyle = t4;
    ctx.font = '28px Manrope, "Segoe UI", sans-serif';
    ctx.fillText("Time Listened", leftX, metricsY);
    ctx.fillText("Top Genre", rightX, metricsY);

    ctx.fillStyle = t1;
    ctx.font = 'bold 54px Manrope, "Segoe UI", sans-serif';
    ctx.fillText(formatListeningTime(summary.totalMinutes), leftX, metricsY + 76);

    ctx.fillStyle = accent;
    ctx.font = 'bold 52px Manrope, "Segoe UI", sans-serif';
    const genreLines = wrapTextTwoLines(ctx, summary.topGenre || "Eclectic", colMaxW);
    genreLines.forEach((line, idx) => {
      ctx.fillText(line, rightX, metricsY + 68 + idx * 60);
    });
  }

  // Shared footer with small app logo watermark
  await drawWatermarkFooter(ctx, w, h, accent, border);

  // Subtle decorative divider above footer
  ctx.strokeStyle = border;
  ctx.lineWidth = 1.5;
  ctx.beginPath();
  ctx.moveTo(72, h - 148);
  ctx.lineTo(w - 72, h - 148);
  ctx.stroke();

  void t3;

  return new Promise((resolve, reject) => {
    canvas.toBlob(
      (b) => (b ? resolve(b) : reject(new Error("Failed to render recap PNG"))),
      "image/png"
    );
  });
}
