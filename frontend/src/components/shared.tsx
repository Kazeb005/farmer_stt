import type * as React from "react";
import { Leaf, Settings2, X } from "lucide-react";
import type { CropStatus, ExpenseCategory } from "../api";

export function StatusTag({ status }: { status: CropStatus }) {
  return (
    <span className={`status-tag ${status.toLowerCase()}`}>
      <span />
      {status[0] + status.slice(1).toLowerCase()}
    </span>
  );
}

export function RowActions({
  onEdit,
  onDelete,
  extra,
}: {
  onEdit: () => void;
  onDelete: () => void;
  extra?: React.ReactNode;
}) {
  return (
    <div className="row-actions">
      {extra}
      <button className="row-icon" title="Edit record" onClick={onEdit}>
        <Settings2 size={15} />
      </button>
      <button
        className="row-icon danger"
        title="Delete record"
        onClick={onDelete}
      >
        <X size={15} />
      </button>
    </div>
  );
}

export function EmptyState({
  icon: Icon,
  title,
  text,
  action,
}: {
  icon: typeof Leaf;
  title: string;
  text: string;
  action?: React.ReactNode;
}) {
  return (
    <div className="empty-state">
      <div className="empty-icon">
        <Icon size={22} />
      </div>
      <h3>{title}</h3>
      <p>{text}</p>
      {action}
    </div>
  );
}

export function TextField({
  label,
  name,
  value,
  onChange,
  type = "text",
  placeholder,
  required,
  min,
  step,
}: {
  label: string;
  name: string;
  value: string;
  onChange: (name: string, value: string) => void;
  type?: string;
  placeholder?: string;
  required?: boolean;
  min?: string;
  step?: string;
}) {
  return (
    <label className="form-field">
      <span>
        {label}
        {required && <i> *</i>}
      </span>
      <input
        name={name}
        type={type}
        value={value ?? ""}
        placeholder={placeholder}
        required={required}
        min={min}
        step={step}
        onChange={(event) => onChange(name, event.target.value)}
      />
    </label>
  );
}

export function SelectField({
  label,
  name,
  value,
  onChange,
  options,
  required,
}: {
  label: string;
  name: string;
  value: string;
  onChange: (name: string, value: string) => void;
  options: [string, string][];
  required?: boolean;
}) {
  return (
    <label className="form-field">
      <span>
        {label}
        {required && <i> *</i>}
      </span>
      <select
        name={name}
        value={value ?? ""}
        required={required}
        onChange={(event) => onChange(name, event.target.value)}
      >
        <option value="" disabled>
          Select {label.toLowerCase()}
        </option>
        {options.map(([optionValue, optionLabel]) => (
          <option key={optionValue} value={optionValue}>
            {optionLabel}
          </option>
        ))}
      </select>
    </label>
  );
}

export function amount(value: number | null | undefined) {
  return new Intl.NumberFormat(undefined, {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  }).format(value ?? 0);
}

export function dateLabel(value: string | null | undefined) {
  if (!value) return "—";
  return new Intl.DateTimeFormat(undefined, {
    month: "short",
    day: "numeric",
    year: "numeric",
  }).format(new Date(`${value}T00:00:00`));
}

export function categoryLabel(category: ExpenseCategory) {
  return category
    .toLowerCase()
    .replace(/\b\w/g, (character) => character.toUpperCase());
}
