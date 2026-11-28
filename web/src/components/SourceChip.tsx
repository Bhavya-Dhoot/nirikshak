import { chipFor, type ChipInput } from "./chipLogic";
import { fmtMs } from "./format";
import { Tag } from "./doodle";

/** "Where it ran" chip. Text and colour come from chipFor(), computed from stored fields only; Tag only draws it. */
export function SourceChip(props: ChipInput & { latencyMs?: number | null }) {
  const { latencyMs, ...input } = props;
  const c = chipFor(input);
  return (
    <Tag kind={c.kind} title={latencyMs ? `${c.text}, ${fmtMs(latencyMs)}` : c.text}>
      {c.text}
      {latencyMs ? <span className="lat">{fmtMs(latencyMs)}</span> : null}
    </Tag>
  );
}
