import { Leaf, Plus, Sprout, Wheat } from "lucide-react";
import type { Crop, ExpenseList, Field, Harvest } from "../api";
import { amount, dateLabel, EmptyState, RowActions, StatusTag } from "./shared";

export function CropsView({
  crops,
  fields,
  harvests,
  expenses,
  onEdit,
  onDelete,
  onHarvest,
  onExpense,
  onAdd,
}: {
  crops: Crop[];
  fields: Field[];
  harvests: Record<number, Harvest>;
  expenses: Record<number, ExpenseList>;
  onEdit: (crop: Crop) => void;
  onDelete: (crop: Crop) => void;
  onHarvest: (crop: Crop) => void;
  onExpense: (crop: Crop) => void;
  onAdd: () => void;
}) {
  const fieldName = (crop: Crop) =>
    fields.find(
      (field) => field.id === (crop as Crop & { fieldId?: number }).fieldId,
    )?.name ?? "—";
  if (!crops.length)
    return (
      <EmptyState
        icon={Sprout}
        title="No crops to show"
        text={
          fields.length
            ? "Add a crop to begin tracking planting and harvest dates."
            : "Add a field before recording your first crop."
        }
        action={
          fields.length ? (
            <button className="primary-button" onClick={onAdd}>
              <Plus size={16} /> Add crop
            </button>
          ) : null
        }
      />
    );
  return (
    <section className="panel list-panel">
      <div className="panel-heading">
        <div>
          <span className="eyebrow">PLANTING REGISTER</span>
          <h3>
            {crops.length} crop{crops.length === 1 ? "" : "s"}
          </h3>
        </div>
        <button className="quiet-button" onClick={onAdd}>
          <Plus size={15} /> New crop
        </button>
      </div>
      <div className="table-wrap">
        <table className="data-table">
          <thead>
            <tr>
              <th>Crop</th>
              <th>Field</th>
              <th>Planted</th>
              <th>Expected harvest</th>
              <th>Status</th>
              <th>Spend</th>
              <th>
                <span className="sr-only">Actions</span>
              </th>
            </tr>
          </thead>
          <tbody>
            {crops.map((crop) => (
              <tr key={crop.id}>
                <td>
                  <span className="crop-name-mark">
                    <Leaf size={14} />
                  </span>
                  <strong>{crop.name}</strong>
                  <small className="cell-subtext">{crop.type || "Crop"}</small>
                </td>
                <td>{fieldName(crop)}</td>
                <td>{dateLabel(crop.plantingDate)}</td>
                <td>{dateLabel(crop.expectedHarvestDate)}</td>
                <td>
                  <StatusTag status={crop.status} />
                </td>
                <td>{amount(expenses[crop.id]?.total)}</td>
                <td>
                  <RowActions
                    onEdit={() => onEdit(crop)}
                    onDelete={() => onDelete(crop)}
                    extra={
                      crop.status !== "HARVESTED" && !harvests[crop.id] ? (
                        <button
                          className="row-icon"
                          title="Record harvest"
                          onClick={() => onHarvest(crop)}
                        >
                          <Wheat size={15} />
                        </button>
                      ) : (
                        <button
                          className="row-icon"
                          title="Add expense"
                          onClick={() => onExpense(crop)}
                        >
                          <Plus size={16} />
                        </button>
                      )
                    }
                  />
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </section>
  );
}
