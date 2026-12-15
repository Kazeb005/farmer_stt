import { ArrowRight, MapPin as FieldIcon } from "lucide-react";
import type { Crop, Field } from "../api";
import type { View } from "../types";
import { amount, EmptyState, RowActions } from "./shared";

export function FieldsView({
  fields,
  crops,
  onEdit,
  onDelete,
  onCrops,
}: {
  fields: Field[];
  crops: Crop[];
  onEdit: (field: Field) => void;
  onDelete: (field: Field) => void;
  onCrops: (view: View) => void;
}) {
  if (!fields.length)
    return (
      <EmptyState
        icon={FieldIcon}
        title="No fields to show"
        text="Add a field to start organizing your land and crops."
      />
    );
  return (
    <section className="panel list-panel">
      <div className="panel-heading">
        <div>
          <span className="eyebrow">LAND INVENTORY</span>
          <h3>
            {fields.length} field{fields.length === 1 ? "" : "s"}
          </h3>
        </div>
        <span className="table-unit">SIZE · HECTARES</span>
      </div>
      <div className="table-wrap">
        <table className="data-table">
          <thead>
            <tr>
              <th>Field</th>
              <th>Location</th>
              <th>Soil type</th>
              <th>Size</th>
              <th>Crop activity</th>
              <th>
                <span className="sr-only">Actions</span>
              </th>
            </tr>
          </thead>
          <tbody>
            {fields.map((field) => {
              const count = crops.filter(
                (crop) =>
                  (crop as Crop & { fieldId?: number }).fieldId === field.id,
              ).length;
              return (
                <tr key={field.id}>
                  <td>
                    <span className="field-avatar">
                      <FieldIcon size={16} />
                    </span>
                    <strong>{field.name}</strong>
                  </td>
                  <td>{field.location || "—"}</td>
                  <td>{field.soilType || "—"}</td>
                  <td>{amount(field.sizeHectares)} ha</td>
                  <td>
                    <button
                      className="table-link"
                      onClick={() => onCrops("crops")}
                    >
                      {count} crop{count === 1 ? "" : "s"}{" "}
                      <ArrowRight size={13} />
                    </button>
                  </td>
                  <td>
                    <RowActions
                      onEdit={() => onEdit(field)}
                      onDelete={() => onDelete(field)}
                    />
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
    </section>
  );
}
