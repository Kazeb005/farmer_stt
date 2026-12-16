import { useEffect, useState } from "react";
import { Activity, ArrowRight, BarChart3, Beef, CalendarDays, ChevronDown, CircleHelp, ClipboardList, MapPin as FieldIcon, Leaf, LogOut, Menu, Plus, Search, Sprout, Tractor, Wheat, X } from "lucide-react";
import type { Crop, Dashboard, ExpenseList, Field, Harvest, Livestock, Session } from "./api";
import { setToken } from "./api";
import { createExpense, createHarvest, deleteCrop, deleteField, deleteLivestock, getCropExpenses, getCropHarvest, getCrops, getDashboard, getFields, getLivestock, saveCrop, saveField, saveLivestock } from "./services";
import { AuthScreen } from "./components/AuthScreen";
import { CropsView, DashboardView, ExpensesView, FieldsView, HarvestsView, LivestockView } from "./components/views";
import { RecordDialog } from "./components/RecordDialog";
import type { Entity, View } from "./types";

const navigation: { id: View; label: string; icon: typeof Leaf }[] = [
  { id: "dashboard", label: "Overview", icon: BarChart3 },
  { id: "fields", label: "Fields", icon: FieldIcon },
  { id: "crops", label: "Crops", icon: Sprout },
  { id: "harvests", label: "Harvests", icon: Wheat },
  { id: "expenses", label: "Expenses", icon: ClipboardList },
  { id: "livestock", label: "Livestock", icon: Beef },
];

const today = new Date().toISOString().slice(0, 10);
const blankForm = (entity: Entity): Record<string, string> => {
  if (entity === "field")
    return { name: "", location: "", sizeHectares: "", soilType: "" };
  if (entity === "crop")
    return {
      name: "",
      type: "",
      plantingDate: today,
      expectedHarvestDate: "",
      status: "PLANTED",
    };
  if (entity === "harvest")
    return { harvestDate: today, yieldQuantity: "", unit: "KG" };
  if (entity === "expense")
    return { category: "SEEDS", amount: "", expenseDate: today };
  return {
    type: "",
    count: "0",
    healthStatus: "",
    acquisitionDate: today,
    fieldId: "",
  };
};

const titleFor: Record<View, string> = {
  dashboard: "Overview",
  fields: "Your fields",
  crops: "Crop plan",
  harvests: "Harvest records",
  expenses: "Expense ledger",
  livestock: "Livestock",
};

function App() {
  const [session, setSession] = useState<Session | null>(() => {
    const token = localStorage.getItem("farm-token");
    const account = localStorage.getItem("farm-account");
    if (!token || !account) return null;
    setToken(token);
    return JSON.parse(account) as Session;
  });
  const [view, setView] = useState<View>("dashboard");
  const [fields, setFields] = useState<Field[]>([]);
  const [crops, setCrops] = useState<Crop[]>([]);
  const [harvests, setHarvests] = useState<Record<number, Harvest>>({});
  const [expenses, setExpenses] = useState<Record<number, ExpenseList>>({});
  const [livestock, setLivestock] = useState<Livestock[]>([]);
  const [summary, setSummary] = useState<Dashboard | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");
  const [query, setQuery] = useState("");
  const [mobileNav, setMobileNav] = useState(false);
  const [form, setForm] = useState<{
    entity: Entity;
    id?: number;
    cropId?: number;
    values: Record<string, string>;
  } | null>(null);

  async function loadData() {
    setLoading(true);
    setError("");
    try {
      const [nextFields, nextCrops, nextLivestock, nextSummary] =
        await Promise.all([
          getFields(),
          getCrops(),
          getLivestock(),
          getDashboard(),
        ]);
      const cropDetails = await Promise.all(
        nextCrops.map(async (crop) => {
          const [harvest, expenseList] = await Promise.all([
            getCropHarvest(crop.id),
            getCropExpenses(crop.id),
          ]);
          return { cropId: crop.id, harvest, expenseList };
        }),
      );
      setFields(nextFields);
      setCrops(nextCrops);
      setLivestock(nextLivestock);
      setSummary(nextSummary);
      setHarvests(
        Object.fromEntries(
          cropDetails
            .filter((item) => item.harvest)
            .map((item) => [item.cropId, item.harvest!]),
        ),
      );
      setExpenses(
        Object.fromEntries(
          cropDetails.map((item) => [item.cropId, item.expenseList]),
        ),
      );
    } catch (issue) {
      const message =
        issue instanceof Error ? issue.message : "Could not load farm data";
      if (
        message.includes("401") ||
        message.toLowerCase().includes("unauthorized")
      )
        signOut();
      else setError(message);
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    if (session) void loadData();
  }, [session]);

  function signOut() {
    setToken(null);
    localStorage.removeItem("farm-account");
    setSession(null);
    setFields([]);
    setCrops([]);
    setSummary(null);
  }

  function acceptSession(value: Session) {
    setToken(value.token);
    localStorage.setItem("farm-account", JSON.stringify(value));
    setSession(value);
  }

  function openForm(
    entity: Entity,
    values?: Record<string, string>,
    id?: number,
    cropId?: number,
  ) {
    setError("");
    setForm({ entity, id, cropId, values: values ?? blankForm(entity) });
  }

  async function saveForm(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!form) return;
    setError("");
    const { entity, id, cropId, values } = form;
    try {
      if (entity === "field") {
        const payload = {
          ...values,
          sizeHectares: Number(values.sizeHectares),
        };
        await saveField(id, payload);
      } else if (entity === "crop") {
        const payload = {
          name: values.name,
          type: values.type,
          plantingDate: values.plantingDate || null,
          expectedHarvestDate: values.expectedHarvestDate || null,
          status: values.status,
        };
        await saveCrop(id, values.fieldId, payload);
      } else if (entity === "harvest" && cropId) {
        await createHarvest(cropId, {
          ...values,
          yieldQuantity: Number(values.yieldQuantity),
        });
      } else if (entity === "expense" && cropId) {
        await createExpense(cropId, { ...values, amount: Number(values.amount) });
      } else if (entity === "livestock") {
        const payload = {
          ...values,
          count: Number(values.count),
          fieldId: Number(values.fieldId),
          acquisitionDate: values.acquisitionDate || null,
        };
        await saveLivestock(id, payload);
      }
      setForm(null);
      await loadData();
    } catch (issue) {
      setError(
        issue instanceof Error ? issue.message : "Could not save this record",
      );
    }
  }

  async function remove(
    entity: "field" | "crop" | "livestock",
    id: number,
    label: string,
  ) {
    const relatedCropCount =
      entity === "field"
        ? crops.filter(
            (crop) => (crop as Crop & { fieldId?: number }).fieldId === id,
          ).length
        : 0;
    const warning =
      relatedCropCount > 0
        ? ` This field has ${relatedCropCount} crop${relatedCropCount === 1 ? "" : "s"}; remove them first.`
        : "";
    if (!window.confirm(`Delete ${label}?${warning}`)) return;
    try {
      if (entity === "field") await deleteField(id);
      else if (entity === "crop") await deleteCrop(id);
      else await deleteLivestock(id);
      await loadData();
    } catch (issue) {
      setError(
        issue instanceof Error ? issue.message : "Could not delete this record",
      );
    }
  }

  if (!session) return <AuthScreen onAuthenticated={acceptSession} />;

  const filteredFields = fields.filter((field) =>
    `${field.name} ${field.location ?? ""}`
      .toLowerCase()
      .includes(query.toLowerCase()),
  );
  const filteredCrops = crops.filter((crop) =>
    `${crop.name} ${crop.type ?? ""}`
      .toLowerCase()
      .includes(query.toLowerCase()),
  );
  const filteredLivestock = livestock.filter((animal) =>
    `${animal.type} ${animal.healthStatus ?? ""}`
      .toLowerCase()
      .includes(query.toLowerCase()),
  );
  const fieldForCrop = (crop: Crop) =>
    fields.find(
      (field) => field.id === (crop as Crop & { fieldId?: number }).fieldId,
    );

  return (
    <div className="app-shell min-h-screen">
      <aside className={`sidebar ${mobileNav ? "sidebar-open" : ""}`}>
        <div className="brand">
          <span className="brand-mark">
            <Leaf size={19} />
          </span>
          <span>
            Farm Tracker
          </span>
        </div>
        <div className="farm-switcher">
          <div className="farm-avatar">
            <Tractor size={17} />
          </div>
          <div>
            <strong>{session.username}'s farm</strong>
            <small>Farm workspace</small>
          </div>
          <ChevronDown size={16} />
        </div>
        <span className="nav-caption">WORKSPACE</span>
        <nav className="main-nav" aria-label="Main navigation">
          {navigation.map((item) => (
            <button
              key={item.id}
              className={`nav-item ${view === item.id ? "active" : ""}`}
              onClick={() => {
                setView(item.id);
                setMobileNav(false);
                setQuery("");
              }}
            >
              <item.icon size={18} strokeWidth={1.8} />
              <span>{item.label}</span>
              {item.id === "fields" && fields.length > 0 && (
                <span className="nav-count">{fields.length}</span>
              )}
            </button>
          ))}
        </nav>
        <div className="sidebar-bottom">
          <div className="season-note">
            <div className="season-icon">
              <CalendarDays size={16} />
            </div>
            <span>
              <b>Farm season</b>
              <small>
                {new Date().toLocaleDateString(undefined, {
                  month: "long",
                  year: "numeric",
                })}
              </small>
            </span>
            <ArrowRight size={14} />
          </div>
          <div className="profile-row">
            <div className="profile-avatar">
              {session.username.slice(0, 1).toUpperCase()}
            </div>
            <div className="profile-copy">
              <strong>{session.username}</strong>
              <small>{session.email}</small>
            </div>
            <button
              className="icon-button profile-logout"
              title="Sign out"
              onClick={signOut}
            >
              <LogOut size={17} />
            </button>
          </div>
        </div>
      </aside>
      {mobileNav && (
        <button
          className="mobile-scrim"
          aria-label="Close navigation"
          onClick={() => setMobileNav(false)}
        />
      )}

      <main className="main-panel">
        <header className="topbar">
          <button
            className="icon-button mobile-menu"
            title="Open navigation"
            onClick={() => setMobileNav(true)}
          >
            <Menu size={20} />
          </button>
          <div className="breadcrumb">
            <span>Farm</span>
            <ArrowRight size={13} />
            <strong>{titleFor[view]}</strong>
          </div>
          <div className="topbar-actions">
            {view !== "dashboard" && (
              <label className="search-box">
                <Search size={16} />
                <input
                  value={query}
                  onChange={(event) => setQuery(event.target.value)}
                  placeholder="Search this view"
                />
              </label>
            )}
            <span className="today-label">
              {new Date().toLocaleDateString(undefined, {
                weekday: "short",
                month: "short",
                day: "numeric",
              })}
            </span>
            <button
              className="icon-button help-button"
              title="Farm tracker information"
            >
              <CircleHelp size={18} />
            </button>
          </div>
        </header>
        <div className="content-wrap">
          <div className="page-heading">
            <div>
              <div className="eyebrow">FARM MANAGEMENT</div>
              <h1>{titleFor[view]}</h1>
              <p>
                {view === "dashboard"
                  ? "A clear view of what is growing and what is coming in."
                  : sectionSubtitle(view)}
              </p>
            </div>
            <div className="heading-action">
              {view === "fields" && (
                <button
                  className="primary-button"
                  onClick={() => openForm("field")}
                >
                  <Plus size={17} /> Add field
                </button>
              )}
              {view === "crops" && (
                <button
                  className="primary-button"
                  onClick={() => openForm("crop")}
                  disabled={!fields.length}
                >
                  <Plus size={17} /> Add crop
                </button>
              )}
              {view === "livestock" && (
                <button
                  className="primary-button"
                  onClick={() => openForm("livestock")}
                  disabled={!fields.length}
                >
                  <Plus size={17} /> Add record
                </button>
              )}
            </div>
          </div>
          {error && !form && (
            <div className="alert-banner" role="alert">
              <Activity size={17} />
              <span>{error}</span>
              <button
                className="icon-button"
                onClick={() => setError("")}
                title="Dismiss"
              >
                <X size={16} />
              </button>
            </div>
          )}
          {loading && (
            <div className="loading-line">
              <span /> Syncing farm records
            </div>
          )}

          {view === "dashboard" && (
            <DashboardView
              summary={summary}
              fields={fields}
              crops={crops}
              onAddField={() => openForm("field")}
              onView={setView}
            />
          )}
          {view === "fields" && (
            <FieldsView
              fields={filteredFields}
              crops={crops}
              onEdit={(field) =>
                openForm(
                  "field",
                  {
                    name: field.name,
                    location: field.location ?? "",
                    sizeHectares: String(field.sizeHectares),
                    soilType: field.soilType ?? "",
                  },
                  field.id,
                )
              }
              onDelete={(field) => void remove("field", field.id, field.name)}
              onCrops={setView}
            />
          )}
          {view === "crops" && (
            <CropsView
              crops={filteredCrops}
              fields={fields}
              harvests={harvests}
              expenses={expenses}
              onEdit={(crop) =>
                openForm(
                  "crop",
                  cropForm(crop, fieldForCrop(crop)?.id),
                  crop.id,
                )
              }
              onDelete={(crop) => void remove("crop", crop.id, crop.name)}
              onHarvest={(crop) =>
                openForm("harvest", undefined, undefined, crop.id)
              }
              onExpense={(crop) =>
                openForm("expense", undefined, undefined, crop.id)
              }
              onAdd={() => openForm("crop")}
            />
          )}
          {view === "harvests" && (
            <HarvestsView
              crops={filteredCrops}
              harvests={harvests}
              onAdd={(crop) =>
                openForm("harvest", undefined, undefined, crop.id)
              }
            />
          )}
          {view === "expenses" && (
            <ExpensesView
              crops={filteredCrops}
              expenses={expenses}
              onAdd={(crop) =>
                openForm("expense", undefined, undefined, crop.id)
              }
            />
          )}
          {view === "livestock" && (
            <LivestockView
              livestock={filteredLivestock}
              fields={fields}
              onEdit={(animal) =>
                openForm(
                  "livestock",
                  livestockForm(animal, animal.fieldId),
                  animal.id,
                )
              }
              onDelete={(animal) =>
                void remove("livestock", animal.id, animal.type)
              }
            />
          )}
        </div>
      </main>
      {form && (
        <RecordDialog
          form={form}
          fields={fields}
          crops={crops}
          error={error}
          onChange={(values) => setForm({ ...form, values })}
          onClose={() => {
            setForm(null);
            setError("");
          }}
          onSubmit={saveForm}
        />
      )}
    </div>
  );
}

function sectionSubtitle(view: View) {
  return {
    fields: "Land, location and soil details in one place.",
    crops: "Follow every planting from seed to harvest.",
    harvests: "Record yield as crops come in.",
    expenses: "Keep crop costs visible and accounted for.",
    livestock: "A practical record of the animals on your farm.",
    dashboard: "",
  }[view];
}

function cropForm(crop: Crop, fieldId?: number) {
  return {
    name: crop.name,
    type: crop.type ?? "",
    plantingDate: crop.plantingDate ?? "",
    expectedHarvestDate: crop.expectedHarvestDate ?? "",
    status: crop.status,
    fieldId: String(fieldId ?? ""),
  };
}

function livestockForm(animal: Livestock, fieldId?: number) {
  return {
    type: animal.type,
    count: String(animal.count),
    healthStatus: animal.healthStatus ?? "",
    acquisitionDate: animal.acquisitionDate ?? "",
    fieldId: String(fieldId ?? ""),
  };
}

export default App;
