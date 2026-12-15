import { Plus, Sprout, Wheat } from "lucide-react";
import type { Crop, Harvest } from "../api";
import { amount, dateLabel, StatusTag } from "./shared";

export function HarvestsView({
  crops,
  harvests,
  onAdd,
}: {
  crops: Crop[];
  harvests: Record<number, Harvest>;
  onAdd: (crop: Crop) => void;
}) {
  const records = crops.filter((crop) => harvests[crop.id]);
  const pending = crops.filter(
    (crop) => crop.status !== "HARVESTED" && !harvests[crop.id],
  );
  return (
    <div className="stacked-panels">
      <section className="panel list-panel">
        <div className="panel-heading">
          <div>
            <span className="eyebrow">YIELD REGISTER</span>
            <h3>
              {records.length} harvest{records.length === 1 ? "" : "s"} recorded
            </h3>
          </div>
          <span className="calendar-icon">
            <Wheat size={17} />
          </span>
        </div>
        {records.length ? (
          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Crop</th>
                  <th>Harvest date</th>
                  <th>Yield</th>
                  <th>Unit</th>
                </tr>
              </thead>
              <tbody>
                {records.map((crop) => (
                  <tr key={crop.id}>
                    <td>
                      <span className="crop-name-mark">
                        <Wheat size={14} />
                      </span>
                      <strong>{crop.name}</strong>
                    </td>
                    <td>{dateLabel(harvests[crop.id].harvestDate)}</td>
                    <td>{amount(harvests[crop.id].yieldQuantity)}</td>
                    <td>
                      <span className="unit-tag">{harvests[crop.id].unit}</span>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ) : (
          <div className="empty-inline">
            <Wheat size={18} />
            <span>No harvest records yet</span>
          </div>
        )}
      </section>
      {pending.length > 0 && (
        <section className="panel pending-panel">
          <div className="panel-heading">
            <div>
              <span className="eyebrow">READY TO LOG</span>
              <h3>Harvest a crop</h3>
            </div>
          </div>
          <div className="pending-crops">
            {pending.map((crop) => (
              <div className="pending-crop" key={crop.id}>
                <span className="crop-name-mark">
                  <Sprout size={15} />
                </span>
                <strong>{crop.name}</strong>
                <StatusTag status={crop.status} />
                <button className="quiet-button" onClick={() => onAdd(crop)}>
                  <Plus size={14} /> Record yield
                </button>
              </div>
            ))}
          </div>
        </section>
      )}
    </div>
  );
}
