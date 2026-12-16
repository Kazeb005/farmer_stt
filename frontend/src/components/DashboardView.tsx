import { Activity, ArrowRight, CalendarDays, Leaf, MapPin as FieldIcon, Plus, Sprout, TrendingUp, Wheat } from "lucide-react";
import type { Crop, Dashboard, Field } from "../api";
import type { View } from "../types";
import { amount, StatusTag } from "./shared";

export function DashboardView({
  summary,
  fields,
  crops,
  onAddField,
  onView,
}: {
  summary: Dashboard | null;
  fields: Field[];
  crops: Crop[];
  onAddField: () => void;
  onView: (view: View) => void;
}) {
  const upcoming = crops
    .filter((crop) => crop.status !== "HARVESTED" && crop.expectedHarvestDate)
    .sort((a, b) =>
      (a.expectedHarvestDate ?? "").localeCompare(b.expectedHarvestDate ?? ""),
    )
    .slice(0, 4);
  const cropField = (crop: Crop) =>
    fields.find(
      (field) => field.id === (crop as Crop & { fieldId?: number }).fieldId,
    )?.name ?? "Field";
  return (
    <>
      <div className="welcome-strip">
        <div className="welcome-text">
          <span className="welcome-kicker">
            <span className="live-dot" /> SEASON AT A GLANCE
          </span>
          <h2>
            Good work starts
            <br />
            with a good <em>overview.</em>
          </h2>
          <p>Your farm, measured one field at a time.</p>
        </div>
        <div className="field-illustration" aria-hidden="true">
          <div className="sun-disc" />
          <div className="hill hill-back" />
          <div className="hill hill-front" />
          <div className="furrow f-one" />
          <div className="furrow f-two" />
          <div className="furrow f-three" />
          <div className="illustration-stem stem-one">
            <i />
            <b />
          </div>
          <div className="illustration-stem stem-two">
            <i />
            <b />
          </div>
          <div className="illustration-stem stem-three">
            <i />
            <b />
          </div>
        </div>
        <div className="welcome-index">
          FARM TRACKER / 01
          <br />
          <span>GROWING TOGETHER</span>
        </div>
      </div>
      <div className="metric-grid">
        <MetricCard
          label="Registered fields"
          value={summary?.fieldCount ?? 0}
          icon={FieldIcon}
          accent="sage"
          note="land in your care"
        />
        <MetricCard
          label="Active crops"
          value={summary?.activeCropCount ?? 0}
          icon={Sprout}
          accent="gold"
          note="in the ground"
        />
        <MetricCard
          label="Harvested crops"
          value={summary?.harvestedCropCount ?? 0}
          icon={Wheat}
          accent="coral"
          note="ready in the ledger"
        />
        <MetricCard
          label="Total expenses"
          value={amount(summary?.totalExpenses)}
          icon={TrendingUp}
          accent="blue"
          note="across all crop cycles"
        />
      </div>
      {summary?.noData && (
        <div className="empty-state first-run">
          <div className="empty-icon">
            <Sprout size={24} />
          </div>
          <span className="eyebrow">A FRESH START</span>
          <h3>No data yet</h3>
          <p>Add your first field to begin keeping track of your farm.</p>
          <button className="primary-button" onClick={onAddField}>
            <Plus size={17} /> Add your first field
          </button>
        </div>
      )}
      {!summary?.noData && (
        <div className="dashboard-grid">
          <section className="panel crop-summary-panel">
            <div className="panel-heading">
              <div>
                <span className="eyebrow">BY CROP</span>
                <h3>Crop performance</h3>
              </div>
              <button className="text-button" onClick={() => onView("crops")}>
                All crops <ArrowRight size={14} />
              </button>
            </div>
            {summary?.crops.length ? (
              <div className="summary-table-wrap">
                <table className="data-table">
                  <thead>
                    <tr>
                      <th>Crop</th>
                      <th>Field</th>
                      <th>Status</th>
                      <th>Yield</th>
                      <th>Expenses</th>
                    </tr>
                  </thead>
                  <tbody>
                    {summary.crops.map((item) => (
                      <tr key={item.cropId}>
                        <td>
                          <span className="crop-name-mark">
                            <Leaf size={14} />
                          </span>
                          <strong>{item.cropName}</strong>
                        </td>
                        <td>{item.fieldName}</td>
                        <td>
                          <StatusTag status={item.status} />
                        </td>
                        <td>
                          {item.totalYield == null
                            ? "—"
                            : `${amount(item.totalYield)} ${item.yieldUnit?.toLowerCase()}`}
                        </td>
                        <td>{amount(item.totalExpenses)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            ) : (
              <div className="empty-inline">
                <Sprout size={19} />
                <span>No crops recorded yet</span>
                <button onClick={() => onView("fields")}>
                  Go to fields <ArrowRight size={13} />
                </button>
              </div>
            )}
          </section>
          <section className="panel schedule-panel">
            <div className="panel-heading">
              <div>
                <span className="eyebrow">ON THE CALENDAR</span>
                <h3>Coming up</h3>
              </div>
              <span className="calendar-icon">
                <CalendarDays size={17} />
              </span>
            </div>
            {upcoming.length ? (
              <div className="upcoming-list">
                {upcoming.map((crop) => (
                  <div className="upcoming-item" key={crop.id}>
                    <div className="date-tile">
                      <b>
                        {crop.expectedHarvestDate
                          ? new Date(
                              `${crop.expectedHarvestDate}T00:00:00`,
                            ).getDate()
                          : "—"}
                      </b>
                      <small>
                        {crop.expectedHarvestDate
                          ? new Date(`${crop.expectedHarvestDate}T00:00:00`)
                              .toLocaleDateString(undefined, { month: "short" })
                              .toUpperCase()
                          : ""}
                      </small>
                    </div>
                    <div className="upcoming-copy">
                      <strong>{crop.name}</strong>
                      <span>{cropField(crop)} · Expected harvest</span>
                    </div>
                    <ArrowRight size={15} />
                  </div>
                ))}
              </div>
            ) : (
              <div className="schedule-empty">
                <CalendarDays size={20} />
                <span>No upcoming harvest dates</span>
              </div>
            )}
            <button
              className="schedule-link"
              onClick={() => onView("harvests")}
            >
              View harvest records <ArrowRight size={14} />
            </button>
          </section>
        </div>
      )}
      <div className="dashboard-footer">
        <span>
          <span className="footer-seed">
            <Leaf size={13} />
          </span>{" "}
          Thoughtfully tracking the work behind every harvest.
        </span>
        <button onClick={() => onView("fields")}>
          Manage your fields <ArrowRight size={13} />
        </button>
      </div>
    </>
  );
}

export function MetricCard({
  label,
  value,
  icon: Icon,
  accent,
  note,
}: {
  label: string;
  value: string | number;
  icon: typeof Leaf;
  accent: string;
  note: string;
}) {
  return (
    <article className="metric-card">
      <div className={`metric-icon ${accent}`}>
        <Icon size={18} strokeWidth={1.8} />
      </div>
      <span className="metric-label">{label}</span>
      <strong className="metric-value">{value}</strong>
      <span className="metric-note">{note}</span>
      <span className={`metric-corner ${accent}`}>
        <Activity size={13} />
      </span>
    </article>
  );
}
