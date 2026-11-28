import type { SVGProps } from "react";

/** One hand-drawn icon set: 24 px box, fineliner weight, round caps. Paths are slightly irregular on purpose. */
const PATHS = {
  magnifier: "M10.4 3.7a6.5 6.5 0 1 0 4.9 1.9M14.8 15.2l6 6",
  pack: "M3.8 8.6l8.2-4.6 8.2 4.4v8.2l-8.1 4.4-8.3-4.5zM3.9 8.5l8.2 4.5 8-4.5M12 13.1v8",
  seal: "M12 3l2 1.7 2.6-.3.9 2.5 2.3 1.4-.9 2.5.9 2.5-2.3 1.4-.9 2.5-2.6-.3-2 1.7-2-1.7-2.6.3-.9-2.5-2.3-1.4.9-2.5-.9-2.5 2.3-1.4.9-2.5 2.6.3zM9.4 12.3l1.9 1.9 3.4-3.7",
  leaf: "M4.8 19.2c-.2-8 4.7-13.4 14.4-14.4.2 9.4-4.8 14.6-13.4 14.5zM5 19c3.2-4.4 6-7 9.4-9.2",
  calendar: "M4.4 6.6c4.2-.3 10.8-.3 15.3 0v13.2c-4.6.4-10.6.4-15.3 0zM4.5 10.6h15.2M8 3.8v4M16 3.8v4",
  phone: "M8.2 3.4h7.8a1 1 0 0 1 1 1v15.2a1 1 0 0 1-1 1H8.2a1 1 0 0 1-1-1V4.4a1 1 0 0 1 1-1zM10.8 18.3h2.6",
  cloud: "M7.2 18.6a4 4 0 0 1-.8-7.9 5.6 5.6 0 0 1 10.7 1 3.5 3.5 0 0 1 .3 6.9z",
  cloudOff: "M7.2 18.6a4 4 0 0 1-.8-7.9 5.6 5.6 0 0 1 10.7 1 3.5 3.5 0 0 1 .3 6.9zM3.3 3.4l17.6 17.4",
  hourglass: "M6.4 3.6h11.2M6.4 20.5h11.2M7.5 3.7c.2 5 3 6 4.6 8.4-1.6 2.5-4.4 3.5-4.6 8.4M16.5 3.7c-.2 5-3 6-4.6 8.4 1.6 2.5 4.4 3.5 4.6 8.4",
  sync: "M19.3 8.4a8 8 0 0 0-14-1.6M5 3.4v3.6h3.6M4.7 15.6a8 8 0 0 0 14 1.6M19 20.6V17h-3.6",
  check: "M4.4 12.9l5 5L20 6.1",
  cross: "M6 5.8l12.2 12.4M18.2 5.4L5.8 18.6",
  eye: "M2.4 12.2c3-5 6.1-7.2 9.6-7.2s6.6 2.2 9.6 7.2c-3 4.9-6.1 7-9.6 7s-6.6-2.1-9.6-7zM12 9.1a3 3 0 1 0 .2 0",
  arrow: "M3.8 12.6c5.2-.5 10.4-.6 16.2-.1M14.4 6.4l6 6.1-6 5.9",
  camera: "M3.4 8.2h4.2l1.5-2.6h5.9l1.5 2.6h4.2v11.4H3.4zM12 10.6a3.3 3.3 0 1 0 .2 0",
  flag: "M5.6 21V4M5.6 5.2c4-1.6 6 1.4 12 0v8c-6 1.6-8-1.4-12 0",
  feed: "M9 6.5h11.4M9 12h11.4M9 17.5h11.4M3.8 6.5h.6M3.8 12h.6M3.8 17.5h.6",
  clipboard: "M8.2 4.4h7.6v3H8.2zM6 6h-.6v14.6h13.4V6h-.6M9.2 13.2l2.1 2.2 4.3-4.4",
  digest: "M5 4.4c4.6-.3 9.4-.3 14 0v15.3c-4.6.3-9.4.3-14 0zM8.5 9h7M8.5 12.5h7M8.5 16h4",
  ledger: "M3.8 20.2h17M6.6 20v-6.2M11.6 20V6M16.6 20v-9.2",
  routing: "M6 3.8v9.2a4 4 0 0 0 4 4h8.2M15 13.4l3.6 3.6-3.6 3.5M6 3.8L3.4 7M6 3.8L8.6 7",
  flask: "M9.4 3.4h5.2M10.5 3.5v6L5.4 18.3a1.8 1.8 0 0 0 1.6 2.6h10a1.8 1.8 0 0 0 1.6-2.6l-5.1-8.8v-6M8 15.2h8.2",
  info: "M12 21a9 9 0 1 1 .1-18 9 9 0 0 1-.1 18zM12 11v5.4M12 7.6v.5",
  pencil: "M4 20.2l.9-4.5L16.4 4.2a2.1 2.1 0 0 1 3 3L7.9 18.9zM14.4 6.3l3.2 3.1",
  download: "M12 3.8v11.2M7.2 10.5l4.9 4.9 4.8-4.9M5 20.2h14.2",
  signout: "M10.2 4.5H5.6v15h4.6M9 12.2h11.2M16.6 8.6l3.6 3.6-3.6 3.5",
  dash: "M6 12.6h12.2",
  bang: "M12 4.6v9.2M12 18.6v.6",
  box: "M5.2 5.6c4-.7 9-.5 13.6 0 .6 4.4.5 8.8 0 13-4.4.7-9.4.6-13.6 0-.5-4.4-.6-8.6 0-13z",
  chevron: "M9 5.2l7 6.9-7 6.8",
  plus: "M12 5v14M5 12.2h14",
} as const;

export type IconName = keyof typeof PATHS;

export function Icon({ name, size = 18, strokeWidth = 1.9, ...rest }: { name: IconName; size?: number; strokeWidth?: number } & Omit<SVGProps<SVGSVGElement>, "name">) {
  return (
    <svg
      viewBox="0 0 24 24" width={size} height={size} fill="none" stroke="currentColor" strokeWidth={strokeWidth}
      strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" focusable="false" {...rest}
    >
      <path d={PATHS[name]} />
    </svg>
  );
}
