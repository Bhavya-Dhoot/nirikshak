/** ceil(chars / 4) + 300 per image (CONTRACT). */
export function estimateTokens(text: string, imageCount = 0): number {
  return Math.ceil(text.length / 4) + 300 * imageCount;
}
