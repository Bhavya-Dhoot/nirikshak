import { chipFor, type ChipInput } from "./chipLogic";
import { fmtMs } from "./format";

/** "Where it ran" chip. Text and colour come from chipFor(), computed from stored fields only. */
export function SourceChip(props: ChipInput & { latencyMs?: number | null }) {
  const { latencyMs, ...input } = props;
  const c = chipFor(input);
  return (
    <span className={`chip ${c.kind}`} title={latencyMs ? `${c.text}, ${fmtMs(latencyMs)}` : c.text}>
      <i aria-hidden="true" />
      {c.text}
      {latencyMs ? <span className="faint" style={{ fontWeight: 500 }}>{fmtMs(latencyMs)}</span> : null}
    </span>
  );
}
