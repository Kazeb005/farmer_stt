import type * as React from "react";
import { Activity, Check, X } from "lucide-react";
import type { Crop, Field } from "../api";
import type { RecordForm } from "../types";
import { SelectField, TextField } from "./shared";

export function RecordDialog({
  form,
  fields,
  crops,
  error,
  onChange,
  onClose,
  onSubmit,
}: {
  form: RecordForm;
  fields: Field[];
  crops: Crop[];
  error?: string;
  onChange: (values: Record<string, string>) => void;
  onClose: () => void;
  onSubmit: (event: React.FormEvent<HTMLFormElement>) => void;
}) {
  const { entity, id, cropId, values } = form;
  const crop = crops.find((item) => item.id === cropId);
  const heading = `${id ? "Edit" : "Add"} ${entity}`;
  function update(key: string, value: string) {
    onChange({ ...values, [key]: value });
  }
  return (
    <div
      className="dialog-backdrop"
      role="presentation"
      onMouseDown={(event) => {
        if (event.target === event.currentTarget) onClose();
      }}
    >
      <section
        className="record-dialog"
        role="dialog"
        aria-modal="true"
        aria-labelledby="dialog-title"
      >
        <header className="dialog-heading">
          <div>
            <span className="eyebrow">FARM RECORD</span>
            <h2 id="dialog-title">{heading}</h2>
            {crop && (
              <p>
                For <strong>{crop.name}</strong>
              </p>
            )}
          </div>
          <button
            className="icon-button"
            onClick={onClose}
            title="Close dialog"
          >
            <X size={19} />
          </button>
        </header>
        <form onSubmit={onSubmit} className="record-form">
          {error && (
            <div className="alert-banner dialog-alert" role="alert">
              <Activity size={17} />
              <span>{error}</span>
            </div>
          )}
          {entity === "field" && (
            <>
              <TextField
                label="Field name"
                name="name"
                value={values.name}
                onChange={update}
                required
              />
              <TextField
                label="Location"
                name="location"
                value={values.location}
                onChange={update}
                placeholder="Village, district or coordinates"
              />
              <div className="form-two">
                <TextField
                  label="Size (hectares)"
                  name="sizeHectares"
                  value={values.sizeHectares}
                  onChange={update}
                  type="number"
                  min="0.01"
                  step="0.01"
                  required
                />
                <TextField
                  label="Soil type"
                  name="soilType"
                  value={values.soilType}
                  onChange={update}
                  placeholder="e.g. Loam"
                />
              </div>
            </>
          )}
          {entity === "crop" && (
            <>
              {!id && (
                <SelectField
                  label="Field"
                  name="fieldId"
                  value={values.fieldId}
                  onChange={update}
                  required
                  options={fields.map((field) => [
                    String(field.id),
                    field.name,
                  ])}
                />
              )}
              {id && (
                <TextField
                  label="Crop name"
                  name="name"
                  value={values.name}
                  onChange={update}
                  required
                />
              )}
              {!id && (
                <TextField
                  label="Crop name"
                  name="name"
                  value={values.name}
                  onChange={update}
                  required
                />
              )}
              <TextField
                label="Crop type"
                name="type"
                value={values.type}
                onChange={update}
                placeholder="e.g. Hybrid maize"
              />
              <div className="form-two">
                <TextField
                  label="Planting date"
                  name="plantingDate"
                  value={values.plantingDate}
                  onChange={update}
                  type="date"
                />
                <TextField
                  label="Expected harvest"
                  name="expectedHarvestDate"
                  value={values.expectedHarvestDate}
                  onChange={update}
                  type="date"
                />
              </div>
              <SelectField
                label="Status"
                name="status"
                value={values.status}
                onChange={update}
                options={[
                  ["PLANTED", "Planted"],
                  ["GROWING", "Growing"],
                  ["HARVESTED", "Harvested"],
                ]}
              />
            </>
          )}
          {entity === "harvest" && (
            <>
              <div className="form-two">
                <TextField
                  label="Harvest date"
                  name="harvestDate"
                  value={values.harvestDate}
                  onChange={update}
                  type="date"
                  required
                />
                <TextField
                  label="Yield quantity"
                  name="yieldQuantity"
                  value={values.yieldQuantity}
                  onChange={update}
                  type="number"
                  min="0.01"
                  step="0.01"
                  required
                />
              </div>
              <SelectField
                label="Yield unit"
                name="unit"
                value={values.unit}
                onChange={update}
                options={[
                  ["KG", "Kilograms"],
                  ["TONS", "Tons"],
                  ["BAGS", "Bags"],
                ]}
              />
            </>
          )}
          {entity === "expense" && (
            <>
              <SelectField
                label="Category"
                name="category"
                value={values.category}
                onChange={update}
                options={[
                  ["SEEDS", "Seeds"],
                  ["FERTILIZER", "Fertilizer"],
                  ["LABOR", "Labor"],
                  ["EQUIPMENT", "Equipment"],
                ]}
              />
              <div className="form-two">
                <TextField
                  label="Amount"
                  name="amount"
                  value={values.amount}
                  onChange={update}
                  type="number"
                  min="0.01"
                  step="0.01"
                  required
                />
                <TextField
                  label="Date"
                  name="expenseDate"
                  value={values.expenseDate}
                  onChange={update}
                  type="date"
                  required
                />
              </div>
            </>
          )}
          {entity === "livestock" && (
            <>
              <TextField
                label="Animal type"
                name="type"
                value={values.type}
                onChange={update}
                placeholder="e.g. Dairy cattle"
                required
              />
              <div className="form-two">
                <TextField
                  label="Count"
                  name="count"
                  value={values.count}
                  onChange={update}
                  type="number"
                  min="0"
                  step="1"
                  required
                />
                <SelectField
                  label="Field"
                  name="fieldId"
                  value={values.fieldId}
                  onChange={update}
                  required
                  options={fields.map((field) => [
                    String(field.id),
                    field.name,
                  ])}
                />
              </div>
              <div className="form-two">
                <TextField
                  label="Health status"
                  name="healthStatus"
                  value={values.healthStatus}
                  onChange={update}
                  placeholder="e.g. Healthy"
                />
                <TextField
                  label="Acquisition date"
                  name="acquisitionDate"
                  value={values.acquisitionDate}
                  onChange={update}
                  type="date"
                />
              </div>
            </>
          )}
          <div className="dialog-actions">
            <button type="button" className="quiet-button" onClick={onClose}>
              Cancel
            </button>
            <button className="primary-button" type="submit">
              <Check size={16} /> Save {entity}
            </button>
          </div>
        </form>
      </section>
    </div>
  );
}
