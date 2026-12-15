export type View = "dashboard" | "fields" | "crops" | "harvests" | "expenses" | "livestock";
export type Entity = "field" | "crop" | "harvest" | "expense" | "livestock";
export interface RecordForm { entity: Entity; id?: number; cropId?: number; values: Record<string, string> }
