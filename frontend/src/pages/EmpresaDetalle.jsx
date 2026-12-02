import { useEffect, useState } from "react";
import { useNavigate, useParams } from "react-router-dom";
import "../styles/empresas.css";

const API = (import.meta.env.VITE_API_URL || "http://localhost:8080").replace(/\/+$/, "");

function getStoredItem(key) {
  const persisted = localStorage.getItem(key);
  if (persisted !== null) return persisted;
  return sessionStorage.getItem(key);
}

export default function EmpresaDetalle() {
  const { id } = useParams();
  const navigate = useNavigate();
  const [empresa, setEmpresa] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [editing, setEditing] = useState(false);
  const [saving, setSaving] = useState(false);
  const [statusMsg, setStatusMsg] = useState("");
  const [form, setForm] = useState({
    nombre: "",
    razonSocial: "",
    cuit: "",
    ciudad: "",
    calle: "",
    nroCalle: "",
    piso: "",
    departamento: "",
    barrio: "",
    email: ""
  });

  const user = (() => {
    try {
      const raw = getStoredItem("userInfo");
      return raw ? JSON.parse(raw) : null;
    } catch {
      return null;
    }
  })();

  const canEdit = user?.rol === "ADMINISTRADOR" || user?.rol === "EMPRESA";

  useEffect(() => {
    let active = true;
    async function loadEmpresa() {
      try {
        setLoading(true);
        setError("");
        const token = getStoredItem("authToken");
        const headers = { Accept: "application/json;charset=UTF-8" };
        if (token) headers.Authorization = `Bearer ${token}`;

        const res = await fetch(`${API}/empresas/${id}`, { headers });
        if (!res.ok) throw new Error(`HTTP ${res.status}`);
        const data = await res.json();
        if (!active) return;

        setEmpresa(data);
        setForm({
          nombre: data.nombre || "",
          razonSocial: data.razonSocial || "",
          cuit: data.cuit || "",
          ciudad: data.ciudad || "",
          calle: data.calle || "",
          nroCalle: data.nroCalle !== null && data.nroCalle !== undefined ? String(data.nroCalle) : "",
          piso: data.piso || "",
          departamento: data.departamento || "",
          barrio: data.barrio || "",
          email: data.email || ""
        });
      } catch (err) {
        if (active) setError(err.message || "No se pudo cargar el perfil de la empresa.");
      } finally {
        if (active) setLoading(false);
      }
    }
    loadEmpresa();
    return () => { active = false; };
  }, [id]);

  const handleSave = async (e) => {
    e.preventDefault();
    const token = getStoredItem("authToken");
    if (!token) {
      setStatusMsg("Necesitas iniciar sesión para editar.");
      return;
    }
    try {
      setSaving(true);
      setStatusMsg("");
      const payload = {
        ...form,
        nroCalle: form.nroCalle ? parseInt(form.nroCalle, 10) : null,
        contacto: empresa?.contacto || []
      };
      const res = await fetch(`${API}/empresas/${id}`, {
        method: "PUT",
        headers: {
          "Content-Type": "application/json",
          Authorization: `Bearer ${token}`
        },
        body: JSON.stringify(payload)
      });
      if (!res.ok) throw new Error(`Error al guardar (HTTP ${res.status})`);
      setEmpresa((prev) => ({ ...prev, ...payload }));
      setEditing(false);
      setStatusMsg("Perfil de empresa actualizado.");
    } catch (err) {
      setStatusMsg(err.message || "No se pudo actualizar la empresa.");
    } finally {
      setSaving(false);
    }
  };

  if (loading) {
    return (
      <section className="empresas-page">
        <div className="container" style={{ padding: "2rem 0" }}>
          <p>Cargando perfil de empresa...</p>
        </div>
      </section>
    );
  }

  if (error || !empresa) {
    return (
      <section className="empresas-page">
        <div className="container" style={{ padding: "2rem 0" }}>
          <div className="emp-alert error">{error || "Empresa no encontrada"}</div>
          <button className="btn btn-secondary" style={{ marginTop: "1rem" }} onClick={() => navigate("/empresas")}>
            Volver a Empresas
          </button>
        </div>
      </section>
    );
  }

  return (
    <section className="empresas-page">
      <div className="container" style={{ padding: "2rem 0", maxWidth: "820px" }}>
        <button className="back-link" onClick={() => navigate("/empresas")} style={{ marginBottom: "1rem" }}>
          <span aria-hidden="true">&#8592;</span> Volver a Empresas
        </button>

        <div className="job-card" style={{ padding: "1.75rem" }}>
          <div style={{ display: "flex", justifyContent: "space-between", alignItems: "flex-start", gap: "1rem", marginBottom: "1.25rem" }}>
            <div>
              <h1 style={{ margin: 0 }}>{empresa.nombre}</h1>
              {empresa.razonSocial && <p className="muted" style={{ marginTop: "0.25rem" }}>{empresa.razonSocial}</p>}
            </div>
            {canEdit && !editing && (
              <button className="btn btn-primary" onClick={() => setEditing(true)}>
                Editar perfil
              </button>
            )}
          </div>

          {statusMsg && (
            <div className="emp-alert" style={{ marginBottom: "1rem" }}>{statusMsg}</div>
          )}

          {editing ? (
            <form onSubmit={handleSave} style={{ display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(220px, 1fr))", gap: "0.9rem" }}>
              <label>
                Nombre
                <input className="filter-input" value={form.nombre} onChange={(e) => setForm({ ...form, nombre: e.target.value })} required />
              </label>
              <label>
                Razón Social
                <input className="filter-input" value={form.razonSocial} onChange={(e) => setForm({ ...form, razonSocial: e.target.value })} required />
              </label>
              <label>
                CUIT
                <input className="filter-input" value={form.cuit} onChange={(e) => setForm({ ...form, cuit: e.target.value })} />
              </label>
              <label>
                Email
                <input className="filter-input" type="email" value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} />
              </label>
              <label>
                Ciudad
                <input className="filter-input" value={form.ciudad} onChange={(e) => setForm({ ...form, ciudad: e.target.value })} />
              </label>
              <label>
                Calle
                <input className="filter-input" value={form.calle} onChange={(e) => setForm({ ...form, calle: e.target.value })} />
              </label>
              <label>
                Nro Calle
                <input className="filter-input" type="number" value={form.nroCalle} onChange={(e) => setForm({ ...form, nroCalle: e.target.value })} />
              </label>
              <label>
                Barrio
                <input className="filter-input" value={form.barrio} onChange={(e) => setForm({ ...form, barrio: e.target.value })} />
              </label>
              <div style={{ gridColumn: "1 / -1", display: "flex", gap: "0.75rem", marginTop: "0.5rem" }}>
                <button type="submit" className="btn btn-primary" disabled={saving}>
                  {saving ? "Guardando..." : "Guardar cambios"}
                </button>
                <button type="button" className="btn btn-secondary" onClick={() => setEditing(false)} disabled={saving}>
                  Cancelar
                </button>
              </div>
            </form>
          ) : (
            <>
              <dl style={{ display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(220px, 1fr))", gap: "1rem", margin: 0 }}>
                <div>
                  <dt style={{ fontWeight: 600 }}>CUIT</dt>
                  <dd style={{ margin: 0 }}>{empresa.cuit || "No informado"}</dd>
                </div>
                <div>
                  <dt style={{ fontWeight: 600 }}>Email</dt>
                  <dd style={{ margin: 0 }}>{empresa.email || "No informado"}</dd>
                </div>
                <div>
                  <dt style={{ fontWeight: 600 }}>Ciudad</dt>
                  <dd style={{ margin: 0 }}>{empresa.ciudad || "No informada"}</dd>
                </div>
                <div>
                  <dt style={{ fontWeight: 600 }}>Dirección</dt>
                  <dd style={{ margin: 0 }}>
                    {[empresa.calle, empresa.nroCalle, empresa.barrio].filter(Boolean).join(" ") || "No informada"}
                  </dd>
                </div>
              </dl>

              {Array.isArray(empresa.contacto) && empresa.contacto.length > 0 && (
                <div style={{ marginTop: "1.5rem" }}>
                  <h3 style={{ marginBottom: "0.75rem" }}>Contactos</h3>
                  <ul style={{ listStyle: "none", padding: 0, margin: 0, display: "grid", gap: "0.5rem" }}>
                    {empresa.contacto.map((c, idx) => (
                      <li key={c.idContacto || idx} style={{ padding: "0.75rem", background: "#f8fafc", borderRadius: "8px" }}>
                        <strong>{c.nombre} {c.apellido}</strong>
                        {c.emailResponsable && <> · <a href={`mailto:${c.emailResponsable}`}>{c.emailResponsable}</a></>}
                        {c.telefonoResponsable && <> · {c.telefonoResponsable}</>}
                      </li>
                    ))}
                  </ul>
                </div>
              )}
            </>
          )}
        </div>
      </div>
    </section>
  );
}
