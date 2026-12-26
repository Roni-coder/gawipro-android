const { onRequest } = require("firebase-functions/v2/https");
const { defineSecret } = require("firebase-functions/params");
const { initializeApp } = require("firebase-admin/app");
const { getAppCheck } = require("firebase-admin/app-check");
const { GoogleGenAI } = require("@google/genai");

initializeApp();

// Stored encrypted in Google Cloud / Firebase Secret Manager.
// Set via: firebase functions:secrets:set GEMINI_BACKUP_API_KEY
const geminiBackupApiKey = defineSecret("GEMINI_BACKUP_API_KEY");

const PLAN_SYSTEM_INSTRUCTION = `
Kamu adalah GawiPro AI Studio, arsitek rekonstruksi dokumen PDF profesional.
Tugasmu ketika pengguna mengunggah PDF atau foto dokumen dan meminta modifikasi:
1. PELAJARI DULU desain, gaya font (SANS, SERIF, MONO), ukuran font (pt), tata letak kolom, garis pemisah, tabel, skema warna, serta ukuran & orientasi halaman PDF asli.
2. REKONSTRUKSI BAGIAN TEKS DULU DENGAN RAPI ke dalam JSON sesuai skema (textBlocks, dividerLines, headerBanner, table) tanpa tabrakan vertikal.
3. RENCANAKAN visualAssets (LOGO, STAMP, SIGNATURE) untuk digenerate satu per satu di atas latar putih murni (#FFFFFF).
Pastikan output berupa JSON valid sesuai skema AiDocumentPlan.
`.trim();

async function verifyAppCheck(req) {
  const token = req.header("X-Firebase-AppCheck");
  if (!token || typeof token !== "string") {
    throw Object.assign(new Error("Missing X-Firebase-AppCheck token"), { status: 401 });
  }
  try {
    await getAppCheck().verifyToken(token);
  } catch (_err) {
    throw Object.assign(new Error("Invalid Firebase App Check token"), { status: 401 });
  }
}

exports.geminiAiBackup = onRequest(
  {
    region: "asia-southeast1",
    secrets: [geminiBackupApiKey],
    timeoutSeconds: 120,
    memory: "512MiB",
    cors: false,
  },
  async (req, res) => {
    if (req.method !== "POST") {
      res.status(405).json({ ok: false, error: "Method Not Allowed" });
      return;
    }

    try {
      await verifyAppCheck(req);

      const apiKey = geminiBackupApiKey.value();
      if (!apiKey) {
        res.status(500).json({ ok: false, error: "GEMINI_BACKUP_API_KEY secret is not configured on server." });
        return;
      }

      const ai = new GoogleGenAI({ apiKey });
      const body = req.body || {};
      const action = body.action;

      if (action === "plan_document") {
        const promptText = typeof body.promptText === "string" ? body.promptText : "";
        const images = Array.isArray(body.images) ? body.images : [];
        const parts = [];

        if (promptText) {
          parts.push({ text: promptText });
        }
        for (const img of images.slice(0, 6)) {
          if (img && typeof img.data === "string" && typeof img.mimeType === "string") {
            parts.push({
              inlineData: {
                mimeType: img.mimeType,
                data: img.data,
              },
            });
            if (typeof img.caption === "string" && img.caption) {
              parts.push({ text: img.caption });
            }
          }
        }

        const jsonSchemaInstruction = `
Kembalikan HANYA raw JSON valid sesuai struktur berikut (tanpa markdown code fence):
{
  "shouldBuildPdf": boolean,
  "projectTitle": string,
  "designAnalysis": string,
  "assistantReply": string,
  "pageWidthPt": number,
  "pageHeightPt": number,
  "primaryColorHex": string,
  "accentColorHex": string,
  "headerBanner": { "enabled": boolean, "heightNorm": number, "fillHex": string, "titleText": string, "subtitleText": string, "titleColorHex": string } | null,
  "textBlocks": [{ "text": string, "xNorm": number, "yNorm": number, "widthNorm": number, "fontStyle": "SANS"|"SERIF"|"MONO", "fontSizePt": number, "isBold": boolean, "align": "LEFT"|"CENTER"|"RIGHT", "colorHex": string, "backgroundHex": string|null }],
  "dividerLines": [{ "x1Norm": number, "y1Norm": number, "x2Norm": number, "y2Norm": number, "thicknessPt": number, "colorHex": string }],
  "table": { "xNorm": number, "yNorm": number, "widthNorm": number, "headerBgHex": string, "headerTextHex": string, "borderHex": string, "columnWidthsNorm": number[], "headers": string[], "rows": string[][] } | null,
  "visualAssets": [{ "assetType": "LOGO"|"STAMP"|"SIGNATURE", "label": string, "centerX": number, "centerY": number, "widthNorm": number, "heightNorm": number, "rotationDeg": number, "signerOrEntityName": string, "useUserReferencePhotoIndex": number, "generationPrompt": string }]
}`.trim();

        parts.push({ text: jsonSchemaInstruction });

        const response = await ai.models.generateContent({
          model: "gemini-2.5-flash",
          contents: [{ role: "user", parts }],
          config: {
            systemInstruction: PLAN_SYSTEM_INSTRUCTION,
            responseMimeType: "application/json",
            maxOutputTokens: 8192,
          },
        });

        const planJsonText = response.text || "";
        if (!planJsonText.trim()) {
          res.status(502).json({ ok: false, error: "Backup model returned empty response." });
          return;
        }
        res.status(200).json({ ok: true, planJsonText });
        return;
      }

      if (action === "generate_asset") {
        const promptText = typeof body.promptText === "string" ? body.promptText : "";
        if (!promptText.trim()) {
          res.status(400).json({ ok: false, error: "promptText is required." });
          return;
        }

        const parts = [];
        if (body.referenceImage && typeof body.referenceImage.data === "string") {
          parts.push({
            inlineData: {
              mimeType: body.referenceImage.mimeType || "image/png",
              data: body.referenceImage.data,
            },
          });
        }
        parts.push({ text: promptText });

        const response = await ai.models.generateContent({
          model: "gemini-2.5-flash-image",
          contents: [{ role: "user", parts }],
          config: {
            responseModalities: ["IMAGE"],
          },
        });

        const candidates = response.candidates || [];
        let foundImage = null;
        for (const cand of candidates) {
          const candParts = cand?.content?.parts || [];
          for (const part of candParts) {
            if (part.inlineData && part.inlineData.data) {
              foundImage = part.inlineData;
              break;
            }
          }
          if (foundImage) break;
        }

        if (!foundImage) {
          res.status(502).json({ ok: false, error: "Backup image model did not return image bytes." });
          return;
        }

        res.status(200).json({
          ok: true,
          imageBase64: foundImage.data,
          mimeType: foundImage.mimeType || "image/png",
        });
        return;
      }

      res.status(400).json({ ok: false, error: "Unsupported action." });
    } catch (err) {
      const status = typeof err.status === "number" ? err.status : 500;
      console.error("geminiAiBackup error:", err.message || "unknown error");
      res.status(status).json({
        ok: false,
        error: err.message || "Internal backup server error",
      });
    }
  }
);
