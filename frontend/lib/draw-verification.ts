import { createHash } from 'node:crypto'

// Independent re-check of a published draw. Mirrors the lottery draw service's
// SHA256_COUNTER_FISHER_YATES_V1 algorithm (WinnerSelectionService.java) so the
// result shown to students is recomputed here, not just repeated from the server.

export const SUPPORTED_ALGORITHM = 'SHA256_COUNTER_FISHER_YATES_V1'

export type DrawEvidenceInput = {
  seedCommitment: string
  revealedSeed: string
  ticketSnapshotHash: string
  ticketIds: string[]
  algorithmVersion: string
  winnerIds: string[]
}

export type DrawChecks = {
  /** The secret random number revealed after the draw matches the lock published before it. */
  seedMatchesCommitment: boolean
  /** The list of entered tickets matches its published fingerprint. */
  ticketListUnchanged: boolean
  /** Replaying the draw with the revealed number picks exactly the published winners, in order (null: algorithm unknown). */
  winnersReproduced: boolean | null
}

const sha256Hex = (value: string | Buffer) => createHash('sha256').update(value).digest('hex')

function digest(seed: Buffer, counter: bigint) {
  const counterBytes = Buffer.alloc(8)
  counterBytes.writeBigInt64BE(counter)
  return createHash('sha256').update(seed).update(counterBytes).digest()
}

// Same rejection sampling as the Java service: unbiased integer in [0, bound).
function nextInt(seed: Buffer, counter: bigint, bound: number) {
  const space = 2 ** 32
  const limit = space - (space % bound)
  for (let current = counter; ; current++) {
    const value = digest(seed, current).readUInt32BE(0)
    if (value < limit) return value % bound
  }
}

/** Replays the draw: a partial Fisher–Yates shuffle driven by SHA-256(seed ‖ counter). */
export function selectWinners(ticketIds: string[], winnerCount: number, seedHex: string) {
  if (!/^[0-9a-fA-F]{64}$/.test(seedHex)) throw new Error('Seed must be 32 bytes of hexadecimal')
  if (winnerCount < 1 || winnerCount > ticketIds.length) throw new Error('Invalid winner count')
  const seed = Buffer.from(seedHex, 'hex')
  const shuffled = [...ticketIds]
  for (let i = 0; i < winnerCount; i++) {
    const selected = i + nextInt(seed, BigInt(i), shuffled.length - i)
    ;[shuffled[i], shuffled[selected]] = [shuffled[selected], shuffled[i]]
  }
  return shuffled.slice(0, winnerCount)
}

export function verifyDraw(evidence: DrawEvidenceInput): DrawChecks {
  const seedMatchesCommitment = sha256Hex(evidence.revealedSeed) === evidence.seedCommitment.toLowerCase()
  const ticketListUnchanged = sha256Hex(evidence.ticketIds.join('\n')) === evidence.ticketSnapshotHash.toLowerCase()
  let winnersReproduced: boolean | null = null
  if (evidence.algorithmVersion === SUPPORTED_ALGORITHM) {
    try {
      const replay = selectWinners(evidence.ticketIds, evidence.winnerIds.length, evidence.revealedSeed)
      winnersReproduced = replay.length === evidence.winnerIds.length
        && replay.every((id, index) => id === evidence.winnerIds[index])
    } catch {
      winnersReproduced = false
    }
  }
  return { seedMatchesCommitment, ticketListUnchanged, winnersReproduced }
}
