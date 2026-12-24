export interface PowChallenge {
  challengeId: string;
  salt: string;
  difficulty: number;
  minHumanDelayMs: number;
  expiresAt: number;
}

async function sha256Hex(message: string): Promise<string> {
  const data = new TextEncoder().encode(message);
  const hashBuffer = await crypto.subtle.digest('SHA-256', data);
  const bytes = new Uint8Array(hashBuffer);
  let hex = '';
  for (let i = 0; i < bytes.length; i++) {
    hex += bytes[i].toString(16).padStart(2, '0');
  }
  return hex;
}

/**
 * Giải Proof-of-Work trên trình duyệt bằng Web Crypto API (SHA-256).
 * - Nhường event loop mỗi 400 vòng lặp để máy yếu không bị đơ UI.
 * - Đảm bảo chờ đủ minHumanDelayMs để cân bằng máy mạnh/yếu & vượt kiểm tra chống bot.
 */
export async function solvePowChallenge(
  challenge: PowChallenge,
): Promise<{ challengeId: string; nonce: string }> {
  const startTime = Date.now();
  const targetPrefix = '0'.repeat(challenge.difficulty);
  let nonce = 0;

  while (true) {
    const hash = await sha256Hex(`${challenge.salt}:${nonce}`);
    if (hash.startsWith(targetPrefix)) {
      break;
    }
    nonce++;
    if (nonce % 400 === 0) {
      await new Promise((r) => setTimeout(r, 0));
    }
  }

  const elapsed = Date.now() - startTime;
  const remaining = challenge.minHumanDelayMs - elapsed + 50;
  if (remaining > 0) {
    await new Promise((r) => setTimeout(r, remaining));
  }

  return {
    challengeId: challenge.challengeId,
    nonce: String(nonce),
  };
}
