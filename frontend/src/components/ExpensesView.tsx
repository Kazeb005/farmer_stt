import { ArrowDownToLine, ArrowRight, ClipboardList, Plus } from "lucide-react";
import type { Crop, ExpenseList } from "../api";
import { amount, categoryLabel, dateLabel } from "./shared";

export function ExpensesView({
  crops,
  expenses,
  onAdd,
}: {
  crops: Crop[];
  expenses: Record<number, ExpenseList>;
  onAdd: (crop: Crop) => void;
}) {
  const items = crops
    .flatMap((crop) =>
      (expenses[crop.id]?.items ?? []).map((expense) => ({
        ...expense,
        cropName: crop.name,
      })),
    )
    .sort((a, b) => b.expenseDate.localeCompare(a.expenseDate));
  const total = items.reduce((sum, item) => sum + item.amount, 0);
  return (
    <div className="stacked-panels">
      <section className="ledger-total">
        <div>
          <span className="eyebrow">ALL CROP COSTS</span>
          <strong>{amount(total)}</strong>
          <small>{items.length} expense records</small>
        </div>
        <div className="ledger-mark">
          <ArrowDownToLine size={23} />
        </div>
      </section>
      <section className="panel list-panel">
        <div className="panel-heading">
          <div>
            <span className="eyebrow">EXPENSE LEDGER</span>
            <h3>Recent activity</h3>
          </div>
          <span className="table-unit">SORTED BY DATE</span>
        </div>
        {items.length ? (
          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Category</th>
                  <th>Crop</th>
                  <th>Date</th>
                  <th>Amount</th>
                </tr>
              </thead>
              <tbody>
                {items.map((item) => (
                  <tr key={item.id}>
                    <td>
                      <span className="expense-dot" />
                      {categoryLabel(item.category)}
                    </td>
                    <td>
                      <strong>{item.cropName}</strong>
                    </td>
                    <td>{dateLabel(item.expenseDate)}</td>
                    <td className="amount-cell">{amount(item.amount)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ) : (
          <div className="empty-inline">
            <ClipboardList size={18} />
            <span>No expense records yet</span>
          </div>
        )}
      </section>
      {crops.length > 0 && (
        <div className="crop-expense-links">
          <span className="eyebrow">ADD AN EXPENSE</span>
          {crops.map((crop) => (
            <button
              key={crop.id}
              className="expense-crop-button"
              onClick={() => onAdd(crop)}
            >
              <span>
                <Plus size={14} />
                {crop.name}
              </span>
              <ArrowRight size={14} />
            </button>
          ))}
        </div>
      )}
    </div>
  );
}
