import { Beef } from "lucide-react";
import type { Field, Livestock } from "../api";
import { dateLabel, EmptyState, RowActions } from "./shared";

export function LivestockView({
  livestock,
  fields,
  onEdit,
  onDelete,
}: {
  livestock: Livestock[];
  fields: Field[];
  onEdit: (animal: Livestock) => void;
  onDelete: (animal: Livestock) => void;
}) {
  const fieldName = (animal: Livestock) =>
    fields.find(
      (field) =>
        field.id === (animal as Livestock & { fieldId?: number }).fieldId,
    )?.name ?? "—";
  if (!livestock.length)
    return (
      <EmptyState
        icon={Beef}
        title="No livestock records"
        text={
          fields.length
            ? "Keep a simple record of animals and where they are kept."
            : "Add a field first, then link livestock to it."
        }
      />
    );
  return (
    <section className="panel list-panel">
      <div className="panel-heading">
        <div>
          <span className="eyebrow">ANIMAL REGISTER</span>
          <h3>
            {livestock.reduce((sum, animal) => sum + animal.count, 0)} animals ·{" "}
            {livestock.length} record{livestock.length === 1 ? "" : "s"}
          </h3>
        </div>
      </div>
      <div className="table-wrap">
        <table className="data-table">
          <thead>
            <tr>
              <th>Type</th>
              <th>Count</th>
              <th>Field</th>
              <th>Health status</th>
              <th>Acquired</th>
              <th>
                <span className="sr-only">Actions</span>
              </th>
            </tr>
          </thead>
          <tbody>
            {livestock.map((animal) => (
              <tr key={animal.id}>
                <td>
                  <span className="field-avatar animal-avatar">
                    <Beef size={16} />
                  </span>
                  <strong>{animal.type}</strong>
                </td>
                <td>{animal.count}</td>
                <td>{fieldName(animal)}</td>
                <td>
                  <span className="health-tag">
                    <span />
                    {animal.healthStatus || "Not specified"}
                  </span>
                </td>
                <td>{dateLabel(animal.acquisitionDate)}</td>
                <td>
                  <RowActions
                    onEdit={() => onEdit(animal)}
                    onDelete={() => onDelete(animal)}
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
