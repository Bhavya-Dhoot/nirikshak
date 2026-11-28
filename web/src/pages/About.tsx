import { isMock } from "../data";
import { PageHead } from "../components/States";
import { FatArrow, Highlighter, Icon, LogoMark, StickyNote, WobblyBox } from "../components/doodle";

export default function About() {
  return (
    <>
      <PageHead title="About Nirikshak" hi="निरीक्षक" />
      <div className="about-cols">
        <WobblyBox className="panel about-page" seed="about-page">
          <div className="prose">
            <p>
              Nirikshak is a quality-control inspector for food packing lines. An inspector points a phone at a pack, the label and seal are read into
              structured fields, and plain rules decide pass, fail or review. This console is for the supervisor: it shows the floor live, groups failures
              into a corrective-action report, and lets a supervisor hold or release a batch.
            </p>

            <h2>How hybrid inference works</h2>
            <p>
              Every model call goes through one router built on Firebase AI Logic. It prefers the small model that runs on the device, because that is
              instant, free and keeps the photo on the phone. It uses the cloud model when the task needs it: a second opinion on a critical or
              low-confidence result, a CAPA report, a Hindi explanation, or an input larger than the on-device token budget.
            </p>
            <ul>
              <li>The model extracts text from the label. It never decides pass or fail; deterministic rules do.</li>
              <li>Every result records where it ran, and the chip next to it is computed from that record.</li>
              <li>Offline, cloud-only work is queued and drained when the connection returns.</li>
              <li>Thresholds, model names and budgets come from Remote Config, so routing changes without a new build.</li>
            </ul>

            <h2>Using on-device AI in Chrome</h2>
            <ul>
              <li>Desktop Chrome with the built-in Prompt API available. Check the model status chip in the header.</li>
              <li>The first download is a one-time, multi-gigabyte model, so allow disk space and a network connection. Choose Download model in the header; Chrome needs a click to start it.</li>
              <li>Without it the console still works: tasks that could run on-device use the cloud and the chip says Cloud (no local model).</li>
            </ul>

            <h2>Data and privacy</h2>
            <p>
              All demo data is synthetic. By default no pack photo leaves the device; the ledger counts photos uploaded so this stays visible. Only
              prompt text for cloud tasks is sent, and the ledger shows the bytes. Accounts are anonymous and tied to an invite code.
              {isMock ? " This build is running on in-memory demo data, not Firebase." : ""}
            </p>

            <h2>Licence and source</h2>
            <p>
              Nirikshak is open source under the <Highlighter>Apache-2.0</Highlighter> licence. Source:{" "}
              <a href="https://github.com/Bhavya-Dhoot/nirikshak" target="_blank" rel="noreferrer">github.com/Bhavya-Dhoot/nirikshak</a>.
            </p>
          </div>
        </WobblyBox>

        <aside style={{ display: "grid", gap: 26, justifyItems: "start" }} aria-label="Notebook margin notes">
          <WobblyBox className="panel" seed="about-logo"><div className="body" style={{ display: "grid", justifyItems: "center", gap: 6 }}>
            <LogoMark size={96} />
            <h2>The idea</h2>
          </div></WobblyBox>
          <div style={{ display: "flex", alignItems: "center", gap: 10 }}>
            <Icon name="phone" size={26} /><FatArrow length={48} /><Icon name="clipboard" size={26} />
          </div>
          <StickyNote seed="about-note" icon="pencil">Today inspectors fall back to a paper clipboard. This is that notebook, made smart.</StickyNote>
        </aside>
      </div>
    </>
  );
}
