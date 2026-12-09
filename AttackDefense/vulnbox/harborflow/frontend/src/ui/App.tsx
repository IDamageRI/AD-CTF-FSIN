import { FormEvent, useEffect, useMemo, useState } from "react";
import { DashboardShell } from "./DashboardShell";

type User = {
  userId: string;
  email: string;
  username: string;
  accessToken: string;
  refreshToken: string;
};

type Organization = {
  id: string;
  slug: string;
  name: string;
  status: string;
};

type OrganizationMember = {
  organizationId: string;
  userId: string;
  email: string;
  roleCode: string;
};

type Vessel = {
  id: string;
  name: string;
  imoNumber: string;
  type: string;
  flagCountry?: string;
  cargoCapacity?: number;
  maxDraft?: number;
  status: string;
};

type Port = {
  id: string;
  code: string;
  name: string;
  country?: string;
  city?: string;
  maxDraft?: number;
  status: string;
};

type Voyage = {
  id: string;
  vesselId: string;
  departurePortId: string;
  arrivalPortId: string;
  voyageNumber: string;
  plannedDepartureAt: string;
  plannedArrivalAt: string;
  status: string;
};

type CargoOrder = {
  id: string;
  voyageId: string;
  customerName: string;
  cargoType: string;
  weight: number;
  volume?: number;
  quotedPrice?: number;
  currency?: string;
  trackingToken?: string;
  status: string;
};

type DocumentItem = {
  id: string;
  targetType: string;
  targetId: string;
  title: string;
  documentType: string;
  status: string;
  latestVersion: number;
  filePath: string;
};

type MaintenanceEvent = {
  id: string;
  vesselId: string;
  eventType: string;
  scheduledAt: string;
  completedAt?: string;
  status: string;
  notes?: string;
};

type CrewMember = {
  id: string;
  fullName: string;
  rankCode: string;
  email?: string;
  certificateExpiresAt?: string;
  status: string;
};

type ReportExport = {
  id: string;
  exportType: string;
  targetType: string;
  targetId: string;
  outputFormat?: string;
  status: string;
  downloadToken?: string;
};

type AccessLink = {
  id: string;
  targetType: string;
  targetId: string;
  linkType: string;
  token: string;
  expiresAt: string;
  maxUses: number;
  usedCount: number;
  status: string;
};

type IntegrationPayload = {
  id: string;
  sourceCode: string;
  entityType: string;
  externalId?: string;
  processingStatus: string;
};

type Notice = {
  kind: "success" | "error" | "info";
  message: string;
};

type WorkspaceData = {
  vessels: Vessel[];
  ports: Port[];
  voyages: Voyage[];
  cargo: CargoOrder[];
  documents: DocumentItem[];
  maintenance: MaintenanceEvent[];
  crew: CrewMember[];
  reports: ReportExport[];
  accessLinks: AccessLink[];
  integrationPayloads: IntegrationPayload[];
};

const roleOptions = [
  ["ORG_ADMIN", "Администратор организации"],
  ["FLEET_MANAGER", "Менеджер флота"],
  ["PORT_OPERATOR", "Оператор портов"],
  ["VOYAGE_PLANNER", "Планировщик рейсов"],
  ["CARGO_CLIENT", "Клиент грузов"],
  ["INSPECTOR", "Инспектор"],
  ["CREW_MANAGER", "Менеджер экипажа"],
  ["VIEWER", "Наблюдатель"]
] as [string, string][];

const sectionRoles: Record<string, string[]> = {
  overview: ["ORG_ADMIN", "FLEET_MANAGER", "PORT_OPERATOR", "VOYAGE_PLANNER", "CARGO_CLIENT", "INSPECTOR", "CREW_MANAGER", "VIEWER"],
  fleet: ["ORG_ADMIN", "FLEET_MANAGER"],
  voyages: ["ORG_ADMIN", "FLEET_MANAGER", "PORT_OPERATOR", "VOYAGE_PLANNER"],
  cargo: ["ORG_ADMIN", "VOYAGE_PLANNER", "CARGO_CLIENT"],
  documents: ["ORG_ADMIN", "FLEET_MANAGER", "INSPECTOR", "CREW_MANAGER"],
  crew: ["ORG_ADMIN", "CREW_MANAGER", "INSPECTOR"],
  access: ["ORG_ADMIN", "FLEET_MANAGER", "VOYAGE_PLANNER", "CARGO_CLIENT"],
  reports: ["ORG_ADMIN", "FLEET_MANAGER", "VOYAGE_PLANNER", "INSPECTOR"],
  integration: ["ORG_ADMIN", "FLEET_MANAGER"],
  members: ["ORG_ADMIN"]
};

const emptyData: WorkspaceData = {
  vessels: [],
  ports: [],
  voyages: [],
  cargo: [],
  documents: [],
  maintenance: [],
  crew: [],
  reports: [],
  accessLinks: [],
  integrationPayloads: []
};

const futureDate = (days: number) => {
  const date = new Date();
  date.setDate(date.getDate() + days);
  return date.toISOString().slice(0, 16);
};

const toInstant = (value: string) => new Date(value).toISOString();

const randomSuffix = () => Math.floor(Date.now() % 10000000).toString().padStart(7, "0");

function readStoredUser(): User | null {
  const raw = localStorage.getItem("harborflow.user");
  if (!raw) {
    return null;
  }
  try {
    return JSON.parse(raw) as User;
  } catch {
    localStorage.removeItem("harborflow.user");
    return null;
  }
}

export function App() {
  const [user, setUser] = useState<User | null>(() => readStoredUser());
  const [organizations, setOrganizations] = useState<Organization[]>([]);
  const [selectedOrgId, setSelectedOrgId] = useState<string>(() => localStorage.getItem("harborflow.orgId") ?? "");
  const [currentRoles, setCurrentRoles] = useState<string[]>([]);
  const [members, setMembers] = useState<OrganizationMember[]>([]);
  const [data, setData] = useState<WorkspaceData>(emptyData);
  const [activeSection, setActiveSection] = useState("overview");
  const [notice, setNotice] = useState<Notice | null>(null);
  const [loading, setLoading] = useState(false);

  const selectedOrg = useMemo(
    () => organizations.find((org) => org.id === selectedOrgId) ?? null,
    [organizations, selectedOrgId]
  );

  const request = async <T,>(path: string, options: RequestInit = {}): Promise<T> => {
    const headers: Record<string, string> = {
      "Content-Type": "application/json"
    };

    if (user?.accessToken) {
      headers.Authorization = `Bearer ${user.accessToken}`;
    }

    const response = await fetch(path, {
      ...options,
      headers: {
        ...headers,
        ...(options.headers ?? {})
      }
    });

    if (!response.ok) {
      let message = `Операция не выполнена (${response.status})`;
      try {
        const payload = await response.json();
        message = payload.message ?? payload.error ?? message;
      } catch {
        // ignore non-json error body
      }
      throw new Error(message);
    }

    if (response.status === 204) {
      return undefined as T;
    }

    return response.json() as Promise<T>;
  };

  const showNotice = (kind: Notice["kind"], message: string) => {
    setNotice({ kind, message });
  };

  const runAction = async (message: string, action: () => Promise<void>) => {
    setLoading(true);
    setNotice(null);
    try {
      await action();
      showNotice("success", message);
    } catch (error) {
      showNotice("error", error instanceof Error ? error.message : "Неизвестная ошибка");
    } finally {
      setLoading(false);
    }
  };

  const loadOrganizations = async () => {
    if (!user) {
      setOrganizations([]);
      return;
    }
    const list = await request<Organization[]>("/api/v1/orgs");
    setOrganizations(list);
    if (!selectedOrgId && list.length > 0) {
      setSelectedOrgId(list[0].id);
      localStorage.setItem("harborflow.orgId", list[0].id);
    }
  };

  const loadWorkspace = async (orgId: string) => {
    if (!orgId) {
      setData(emptyData);
      return;
    }

    const roles = await request<string[]>(`/api/v1/orgs/${orgId}/roles/me`);
    setCurrentRoles(roles);
    if (roles.includes("ORG_ADMIN")) {
      const orgMembers = await request<OrganizationMember[]>(`/api/v1/orgs/${orgId}/members`);
      setMembers(orgMembers);
    } else {
      setMembers([]);
    }

    const [vessels, ports, voyages, cargo, documents, maintenance, crew, reports, accessLinks, integrationPayloads] = await Promise.all([
      request<Vessel[]>(`/api/v1/orgs/${orgId}/vessels`),
      request<Port[]>(`/api/v1/orgs/${orgId}/ports`),
      request<Voyage[]>(`/api/v1/orgs/${orgId}/voyages`),
      request<CargoOrder[]>(`/api/v1/orgs/${orgId}/cargo-orders`),
      request<DocumentItem[]>(`/api/v1/orgs/${orgId}/documents`),
      request<MaintenanceEvent[]>(`/api/v1/orgs/${orgId}/maintenance-events`),
      request<CrewMember[]>(`/api/v1/orgs/${orgId}/crew/members`),
      request<ReportExport[]>(`/api/v1/orgs/${orgId}/reports/exports`),
      request<AccessLink[]>(`/api/v1/orgs/${orgId}/access-links`),
      request<IntegrationPayload[]>(`/api/v1/orgs/${orgId}/integration/payloads`)
    ]);

    setData({ vessels, ports, voyages, cargo, documents, maintenance, crew, reports, accessLinks, integrationPayloads });
  };

  const hasAnyRole = (roles: string[]) => currentRoles.includes("ORG_ADMIN") || roles.some((role) => currentRoles.includes(role));

  const canAccessSection = (section: string) => {
    const allowedRoles = sectionRoles[section] ?? [];
    return allowedRoles.length === 0 || hasAnyRole(allowedRoles);
  };

  useEffect(() => {
    if (!user) {
      return;
    }
    loadOrganizations().catch((error) => showNotice("error", error.message));
  }, [user?.userId]);

  useEffect(() => {
    if (!user || !selectedOrgId) {
      setData(emptyData);
      return;
    }
    localStorage.setItem("harborflow.orgId", selectedOrgId);
    loadWorkspace(selectedOrgId).catch((error) => showNotice("error", error.message));
  }, [user?.userId, selectedOrgId]);

  const register = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    runAction("Пользователь зарегистрирован", async () => {
      const auth = await request<User>("/api/v1/auth/register", {
        method: "POST",
        body: JSON.stringify({
          email: form.get("email"),
          username: form.get("username"),
          password: form.get("password")
        })
      });
      setUser(auth);
      localStorage.setItem("harborflow.user", JSON.stringify(auth));
    });
  };

  const login = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    runAction("Вход выполнен", async () => {
      const auth = await request<User>("/api/v1/auth/login", {
        method: "POST",
        body: JSON.stringify({
          usernameOrEmail: form.get("usernameOrEmail"),
          password: form.get("password")
        })
      });
      setUser(auth);
      localStorage.setItem("harborflow.user", JSON.stringify(auth));
    });
  };

  const logout = () => {
    localStorage.removeItem("harborflow.user");
    localStorage.removeItem("harborflow.orgId");
    setUser(null);
    setSelectedOrgId("");
    setOrganizations([]);
    setCurrentRoles([]);
    setMembers([]);
    setData(emptyData);
  };

  const createOrganization = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    const slug = normalizeSlug(String(form.get("slug") || form.get("name") || ""));
    if (slug.length < 3) {
      showNotice("error", "Код организации должен содержать минимум 3 допустимых символа");
      return;
    }
    runAction("Организация создана", async () => {
      const org = await request<Organization>("/api/v1/orgs", {
        method: "POST",
        body: JSON.stringify({
          name: form.get("name"),
          slug
        })
      });
      await loadOrganizations();
      setSelectedOrgId(org.id);
      localStorage.setItem("harborflow.orgId", org.id);
      formElement.reset();
    });
  };

  const addOrganizationMember = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    runAction("Участник добавлен", async () => {
      const orgId = requireOrg();
      await request(`/api/v1/orgs/${orgId}/members`, {
        method: "POST",
        body: JSON.stringify({
          email: form.get("email"),
          username: form.get("username"),
          roleCode: form.get("roleCode")
        })
      });
      setMembers(await request<OrganizationMember[]>(`/api/v1/orgs/${orgId}/members`));
      formElement.reset();
    });
  };

  const requireOrg = () => {
    if (!selectedOrgId) {
      throw new Error("Сначала выберите или создайте организацию");
    }
    return selectedOrgId;
  };

  const createVessel = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    runAction("Судно добавлено", async () => {
      const orgId = requireOrg();
      await request(`/api/v1/orgs/${orgId}/vessels`, {
        method: "POST",
        body: JSON.stringify({
          imoNumber: form.get("imoNumber"),
          mmsi: form.get("mmsi"),
          name: form.get("name"),
          type: form.get("type"),
          flagCountry: form.get("flagCountry"),
          buildYear: Number(form.get("buildYear")),
          grossTonnage: Number(form.get("grossTonnage")),
          deadweight: Number(form.get("deadweight")),
          cargoCapacity: Number(form.get("cargoCapacity")),
          maxDraft: Number(form.get("maxDraft"))
        })
      });
      await loadWorkspace(orgId);
      formElement.reset();
    });
  };

  const createPort = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    runAction("Порт добавлен", async () => {
      const orgId = requireOrg();
      await request(`/api/v1/orgs/${orgId}/ports`, {
        method: "POST",
        body: JSON.stringify({
          code: form.get("code"),
          name: form.get("name"),
          country: form.get("country"),
          city: form.get("city"),
          maxDraft: Number(form.get("maxDraft"))
        })
      });
      await loadWorkspace(orgId);
      formElement.reset();
    });
  };

  const createVoyage = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    runAction("Рейс создан", async () => {
      const orgId = requireOrg();
      await request(`/api/v1/orgs/${orgId}/voyages`, {
        method: "POST",
        body: JSON.stringify({
          vesselId: form.get("vesselId"),
          departurePortId: form.get("departurePortId"),
          arrivalPortId: form.get("arrivalPortId"),
          voyageNumber: form.get("voyageNumber"),
          plannedDepartureAt: toInstant(String(form.get("plannedDepartureAt"))),
          plannedArrivalAt: toInstant(String(form.get("plannedArrivalAt")))
        })
      });
      await loadWorkspace(orgId);
      formElement.reset();
    });
  };

  const createCargo = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    runAction("Грузовая заявка создана", async () => {
      const orgId = requireOrg();
      await request(`/api/v1/orgs/${orgId}/cargo-orders`, {
        method: "POST",
        body: JSON.stringify({
          voyageId: form.get("voyageId"),
          customerName: form.get("customerName"),
          cargoType: form.get("cargoType"),
          weight: Number(form.get("weight")),
          volume: Number(form.get("volume")),
          quotedPrice: Number(form.get("quotedPrice")),
          currency: form.get("currency"),
          hazardousClass: form.get("hazardousClass")
        })
      });
      await loadWorkspace(orgId);
      formElement.reset();
    });
  };

  const createDocument = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    runAction("Документ добавлен", async () => {
      const orgId = requireOrg();
      await request(`/api/v1/orgs/${orgId}/documents`, {
        method: "POST",
        body: JSON.stringify({
          targetType: form.get("targetType"),
          targetId: form.get("targetId"),
          title: form.get("title"),
          documentType: form.get("documentType"),
          filePath: form.get("filePath"),
          contentBase64: encodeBase64(String(form.get("content") || "HarborFlow document"))
        })
      });
      await loadWorkspace(orgId);
      formElement.reset();
    });
  };

  const downloadDocument = async (documentId: string) => {
    const orgId = requireOrg();
    if (!user?.accessToken) {
      throw new Error("Требуется авторизация");
    }

    const response = await fetch(`/api/v1/orgs/${orgId}/documents/${documentId}/download`, {
      method: "GET",
      headers: {
        Authorization: `Bearer ${user.accessToken}`
      }
    });

    if (!response.ok) {
      let message = `Не удалось скачать документ (${response.status})`;
      try {
        const payload = await response.json();
        message = payload.message ?? payload.error ?? message;
      } catch {
        // ignore non-json error body
      }
      throw new Error(message);
    }

    const blob = await response.blob();
    const contentDisposition = response.headers.get("Content-Disposition") ?? "";
    const match = contentDisposition.match(/filename="?([^"]+)"?/i);
    const fileName = match?.[1] ?? `document-${documentId}`;
    const url = URL.createObjectURL(blob);
    const link = document.createElement("a");
    link.href = url;
    link.download = fileName;
    document.body.appendChild(link);
    link.click();
    link.remove();
    URL.revokeObjectURL(url);
  };

  const shareDocument = (documentId: string) => {
    runAction("Ссылка на документ создана", async () => {
      const orgId = requireOrg();
      const link = await request<AccessLink>(`/api/v1/orgs/${orgId}/documents/${documentId}/share`, {
        method: "POST",
        body: JSON.stringify({
          expiresAt: new Date(Date.now() + 7 * 24 * 60 * 60 * 1000).toISOString(),
          maxUses: 3
        })
      });
      navigator.clipboard?.writeText(`${location.origin}/api/v1/documents/share/${link.token}`).catch(() => undefined);
      showNotice("success", "Ссылка создана и скопирована, если браузер разрешил доступ к clipboard");
    });
  };

  const createMaintenance = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    runAction("Сервисное событие создано", async () => {
      const orgId = requireOrg();
      await request(`/api/v1/orgs/${orgId}/maintenance-events`, {
        method: "POST",
        body: JSON.stringify({
          vesselId: form.get("vesselId"),
          eventType: form.get("eventType"),
          scheduledAt: toInstant(String(form.get("scheduledAt"))),
          notes: form.get("notes")
        })
      });
      await loadWorkspace(orgId);
      formElement.reset();
    });
  };

  const completeMaintenance = (eventId: string) => {
    runAction("Событие закрыто", async () => {
      const orgId = requireOrg();
      await request(`/api/v1/orgs/${orgId}/maintenance-events/${eventId}/complete`, {
        method: "PATCH",
        body: JSON.stringify({
          completedAt: new Date().toISOString(),
          notes: "Completed from operations console"
        })
      });
      await loadWorkspace(orgId);
    });
  };

  const createCrewMember = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    runAction("Член экипажа добавлен", async () => {
      const orgId = requireOrg();
      await request(`/api/v1/orgs/${orgId}/crew/members`, {
        method: "POST",
        body: JSON.stringify({
          fullName: form.get("fullName"),
          rankCode: form.get("rankCode"),
          email: form.get("email"),
          certificateExpiresAt: toInstant(String(form.get("certificateExpiresAt")))
        })
      });
      await loadWorkspace(orgId);
      formElement.reset();
    });
  };

  const assignCrew = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    runAction("Назначение экипажа создано", async () => {
      const orgId = requireOrg();
      await request(`/api/v1/orgs/${orgId}/crew/assignments`, {
        method: "POST",
        body: JSON.stringify({
          crewMemberId: form.get("crewMemberId"),
          vesselId: form.get("vesselId"),
          assignedFrom: toInstant(String(form.get("assignedFrom")))
        })
      });
      formElement.reset();
    });
  };

  const createAccessLink = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    runAction("Временная ссылка создана", async () => {
      const orgId = requireOrg();
      const link = await request<AccessLink>(`/api/v1/orgs/${orgId}/access-links`, {
        method: "POST",
        body: JSON.stringify({
          targetType: form.get("targetType"),
          targetId: form.get("targetId"),
          linkType: form.get("linkType"),
          expiresAt: toInstant(String(form.get("expiresAt"))),
          maxUses: Number(form.get("maxUses"))
        })
      });
      setData((current) => ({ ...current, accessLinks: [link, ...current.accessLinks] }));
      navigator.clipboard?.writeText(`${location.origin}/api/v1/access/${link.token}`).catch(() => undefined);
      showNotice("success", "Временная ссылка создана и скопирована, если браузер разрешил доступ к clipboard");
      formElement.reset();
    });
  };

  const createReport = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    runAction("Отчет поставлен в очередь", async () => {
      const orgId = requireOrg();
      const report = await request<ReportExport>(`/api/v1/orgs/${orgId}/reports/exports`, {
        method: "POST",
        body: JSON.stringify({
          exportType: form.get("exportType"),
          targetType: form.get("targetType"),
          targetId: form.get("targetId"),
          outputFormat: form.get("outputFormat")
        })
      });
      setData((current) => ({ ...current, reports: [report, ...current.reports] }));
      formElement.reset();
    });
  };

  const createIntegrationPayload = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    runAction("Импортный payload принят", async () => {
      const orgId = requireOrg();
      let payload: unknown;
      try {
        payload = JSON.parse(String(form.get("payload")));
      } catch {
        throw new Error("Payload должен быть валидным JSON");
      }
      const response = await request<IntegrationPayload>(`/api/v1/orgs/${orgId}/integration/${form.get("sourceCode")}/payloads`, {
        method: "POST",
        body: JSON.stringify({
          entityType: form.get("entityType"),
          externalId: form.get("externalId"),
          payload
        })
      });
      showNotice("success", `Импорт принят: ${response.processingStatus}`);
      setData((current) => ({ ...current, integrationPayloads: [response, ...current.integrationPayloads] }));
      formElement.reset();
    });
  };

  const createDemoData = () => {
    runAction("Демонстрационный контур создан", async () => {
      const orgId = requireOrg();
      const suffix = randomSuffix();
      const vessel = await request<Vessel>(`/api/v1/orgs/${orgId}/vessels`, {
        method: "POST",
        body: JSON.stringify({
          imoNumber: `IMO${suffix}`,
          mmsi: `2${suffix}1`,
          name: `Corporate Vessel ${suffix}`,
          type: "CONTAINER",
          flagCountry: "Norway",
          buildYear: 2020,
          grossTonnage: 52000,
          deadweight: 42000,
          cargoCapacity: 3000,
          maxDraft: 10.5
        })
      });
      const departure = await request<Port>(`/api/v1/orgs/${orgId}/ports`, {
        method: "POST",
        body: JSON.stringify({ code: `D${suffix}`, name: `Departure ${suffix}`, country: "Norway", city: "Oslo", maxDraft: 15 })
      });
      const arrival = await request<Port>(`/api/v1/orgs/${orgId}/ports`, {
        method: "POST",
        body: JSON.stringify({ code: `A${suffix}`, name: `Arrival ${suffix}`, country: "Netherlands", city: "Rotterdam", maxDraft: 15 })
      });
      const voyage = await request<Voyage>(`/api/v1/orgs/${orgId}/voyages`, {
        method: "POST",
        body: JSON.stringify({
          vesselId: vessel.id,
          departurePortId: departure.id,
          arrivalPortId: arrival.id,
          voyageNumber: `VOY-${suffix}`,
          plannedDepartureAt: new Date(Date.now() + 24 * 60 * 60 * 1000).toISOString(),
          plannedArrivalAt: new Date(Date.now() + 3 * 24 * 60 * 60 * 1000).toISOString()
        })
      });
      await request(`/api/v1/orgs/${orgId}/cargo-orders`, {
        method: "POST",
        body: JSON.stringify({
          voyageId: voyage.id,
          customerName: "North Sea Logistics",
          cargoType: "GENERAL",
          weight: 1200,
          volume: 420,
          quotedPrice: 9700,
          currency: "USD",
          hazardousClass: "NONE"
        })
      });
      await loadWorkspace(orgId);
    });
  };

  if (!user) {
    return (
      <DashboardShell compact>
        <section className="auth-layout">
          <div className="auth-copy">
            <p className="section-label">HarborFlow</p>
            <h1>Корпоративная консоль морских операций</h1>
            <p>
              Управление организациями, судами, рейсами, грузами, документами,
              экипажем, доступами, импортами и отчетами из одного рабочего пространства.
            </p>
          </div>
          <div className="auth-panels">
            <FormPanel title="Вход" onSubmit={login}>
              <TextInput name="usernameOrEmail" label="Email или имя пользователя" required />
              <TextInput name="password" label="Пароль" type="password" required />
              <SubmitButton loading={loading}>Войти</SubmitButton>
            </FormPanel>
            <FormPanel title="Регистрация" onSubmit={register}>
              <TextInput name="email" label="Email" type="email" required />
              <TextInput name="username" label="Имя пользователя" required />
              <TextInput name="password" label="Пароль" type="password" minLength={8} required />
              <SubmitButton loading={loading}>Создать пользователя</SubmitButton>
            </FormPanel>
          </div>
        </section>
        <NoticeView notice={notice} />
      </DashboardShell>
    );
  }

  return (
    <DashboardShell
      username={user.username}
      onLogout={logout}
      navigation={([
        ["overview", "Обзор"],
        ["fleet", "Флот"],
        ["voyages", "Рейсы"],
        ["cargo", "Грузы"],
        ["documents", "Документы"],
        ["crew", "Экипаж"],
        ["access", "Доступы"],
        ["reports", "Отчеты"],
        ["integration", "Импорт"],
        ["members", "Участники"]
      ] as [string, string][]).filter(([section]) => canAccessSection(section))}
      activeSection={activeSection}
      onNavigate={setActiveSection}
    >
      <section className="workspace-header">
        <div>
          <p className="section-label">Рабочее пространство</p>
          <h1>{selectedOrg?.name ?? "Организация не выбрана"}</h1>
          <p className="page-summary">
            Управляйте операционными объектами организации без отображения технических маршрутов и внутренних деталей платформы.
          </p>
        </div>
        <div className="workspace-actions">
          <select value={selectedOrgId} onChange={(event) => setSelectedOrgId(event.target.value)}>
            <option value="">Выберите организацию</option>
            {organizations.map((org) => (
              <option key={org.id} value={org.id}>{org.name}</option>
            ))}
          </select>
          <button className="button button-secondary" onClick={() => loadWorkspace(selectedOrgId)} disabled={!selectedOrgId || loading}>Обновить</button>
          <button className="button button-primary" onClick={createDemoData} disabled={!selectedOrgId || loading}>Демо-данные</button>
        </div>
      </section>

      <NoticeView notice={notice} />

      {selectedOrg && (
        <section className="role-strip">
          <span>Ваши роли в организации:</span>
          {currentRoles.length === 0 ? <strong>нет назначенных ролей</strong> : currentRoles.map((role) => <strong key={role}>{role}</strong>)}
        </section>
      )}

      <section className="org-create-row">
        <FormPanel title="Новая организация" onSubmit={createOrganization} compact>
          <div className="inline-form">
            <TextInput name="name" label="Название" placeholder="Harbor Operations Ltd" required />
            <TextInput name="slug" label="Код" placeholder="harbor-ops" required />
            <SubmitButton loading={loading}>Создать</SubmitButton>
          </div>
        </FormPanel>
      </section>

      {activeSection === "overview" && (
        <>
          <section className="metrics-grid">
            <Metric title="Суда" value={data.vessels.length} />
            <Metric title="Порты" value={data.ports.length} />
            <Metric title="Рейсы" value={data.voyages.length} />
            <Metric title="Документы" value={data.documents.length} />
          </section>
          <section className="workspace-grid workspace-grid-balanced">
            <DataPanel title="Последние рейсы" empty="Рейсы пока не созданы">
              {data.voyages.slice(0, 5).map((voyage) => (
                <DataRow key={voyage.id} title={voyage.voyageNumber} meta={findVessel(data.vessels, voyage.vesselId)?.name ?? "Судно"} status={voyage.status} />
              ))}
            </DataPanel>
            <DataPanel title="Операционный контроль" empty="Создайте объекты для контроля">
              <DataRow title="Приватность организации" meta="Объекты изолированы внутри выбранной организации" status="Активно" />
              <DataRow title="Временные ссылки" meta="Документы, грузы и рейсы выдаются по ограниченным токенам" status="Готово" />
              <DataRow title="Проверки домена" meta="Вместимость, осадка, сроки и сертификаты проверяются сервисами" status="Готово" />
            </DataPanel>
          </section>
        </>
      )}

      {activeSection === "fleet" && canAccessSection("fleet") && (
        <section className="workspace-grid">
          <FormPanel title="Добавить судно" onSubmit={createVessel}>
            <TextInput name="imoNumber" label="IMO" placeholder="IMO1234567" pattern="IMO[0-9]{7}" required />
            <TextInput name="mmsi" label="MMSI" placeholder="123456789" />
            <TextInput name="name" label="Название" required />
            <TextInput name="type" label="Тип" defaultValue="CONTAINER" required />
            <TextInput name="flagCountry" label="Флаг" defaultValue="Norway" />
            <TwoColumns>
              <TextInput name="buildYear" label="Год постройки" type="number" defaultValue="2020" required />
              <TextInput name="grossTonnage" label="Валовая вместимость" type="number" defaultValue="52000" required />
            </TwoColumns>
            <TwoColumns>
              <TextInput name="deadweight" label="Дедвейт" type="number" defaultValue="42000" required />
              <TextInput name="cargoCapacity" label="Грузовая вместимость" type="number" defaultValue="3000" required />
            </TwoColumns>
            <TextInput name="maxDraft" label="Максимальная осадка" type="number" step="0.1" defaultValue="10.5" required />
            <SubmitButton loading={loading}>Добавить судно</SubmitButton>
          </FormPanel>
          <DataPanel title="Суда" empty="Суда пока не созданы">
            {data.vessels.map((vessel) => (
              <DataRow key={vessel.id} title={vessel.name} meta={`${vessel.imoNumber} / ${vessel.type} / capacity ${vessel.cargoCapacity ?? "-"}`} status={vessel.status} />
            ))}
          </DataPanel>
        </section>
      )}

      {activeSection === "voyages" && canAccessSection("voyages") && (
        <section className="workspace-grid">
          <div className="form-stack">
            <FormPanel title="Добавить порт" onSubmit={createPort}>
              <TwoColumns>
                <TextInput name="code" label="Код" required />
                <TextInput name="maxDraft" label="Макс. осадка" type="number" step="0.1" defaultValue="15" required />
              </TwoColumns>
              <TextInput name="name" label="Название" required />
              <TwoColumns>
                <TextInput name="country" label="Страна" defaultValue="Norway" />
                <TextInput name="city" label="Город" defaultValue="Oslo" />
              </TwoColumns>
              <SubmitButton loading={loading}>Добавить порт</SubmitButton>
            </FormPanel>
            <FormPanel title="Создать рейс" onSubmit={createVoyage}>
              <SelectInput name="vesselId" label="Судно" items={data.vessels.map((item) => [item.id, item.name])} required />
              <TwoColumns>
                <SelectInput name="departurePortId" label="Порт отправления" items={data.ports.map((item) => [item.id, item.name])} required />
                <SelectInput name="arrivalPortId" label="Порт прибытия" items={data.ports.map((item) => [item.id, item.name])} required />
              </TwoColumns>
              <TextInput name="voyageNumber" label="Номер рейса" required />
              <TwoColumns>
                <TextInput name="plannedDepartureAt" label="Отправление" type="datetime-local" defaultValue={futureDate(1)} required />
                <TextInput name="plannedArrivalAt" label="Прибытие" type="datetime-local" defaultValue={futureDate(3)} required />
              </TwoColumns>
              <SubmitButton loading={loading}>Создать рейс</SubmitButton>
            </FormPanel>
          </div>
          <div className="form-stack">
            <DataPanel title="Порты" empty="Порты пока не созданы">
              {data.ports.map((port) => (
                <DataRow key={port.id} title={port.name} meta={`${port.code} / ${port.city ?? "-"} / draft ${port.maxDraft ?? "-"}`} status={port.status} />
              ))}
            </DataPanel>
            <DataPanel title="Рейсы" empty="Рейсы пока не созданы">
              {data.voyages.map((voyage) => (
                <DataRow key={voyage.id} title={voyage.voyageNumber} meta={`${findVessel(data.vessels, voyage.vesselId)?.name ?? "Судно"} / ${formatDate(voyage.plannedDepartureAt)}`} status={voyage.status} />
              ))}
            </DataPanel>
          </div>
        </section>
      )}

      {activeSection === "cargo" && canAccessSection("cargo") && (
        <section className="workspace-grid">
          <FormPanel title="Создать грузовую заявку" onSubmit={createCargo}>
            <SelectInput name="voyageId" label="Рейс" items={data.voyages.map((item) => [item.id, item.voyageNumber])} required />
            <TextInput name="customerName" label="Клиент" required />
            <TextInput name="cargoType" label="Тип груза" defaultValue="GENERAL" required />
            <TwoColumns>
              <TextInput name="weight" label="Вес" type="number" step="0.1" defaultValue="1000" required />
              <TextInput name="volume" label="Объем" type="number" step="0.1" defaultValue="400" />
            </TwoColumns>
            <TwoColumns>
              <TextInput name="quotedPrice" label="Цена" type="number" step="0.01" defaultValue="9000" />
              <TextInput name="currency" label="Валюта" defaultValue="USD" maxLength={3} />
            </TwoColumns>
            <TextInput name="hazardousClass" label="Класс опасности" defaultValue="NONE" />
            <SubmitButton loading={loading}>Создать груз</SubmitButton>
          </FormPanel>
          <DataPanel title="Грузы" empty="Грузовые заявки пока не созданы">
            {data.cargo.map((cargo) => (
              <DataRow key={cargo.id} title={cargo.customerName} meta={`${cargo.cargoType} / ${cargo.weight} t / ${cargo.quotedPrice ?? "-"} ${cargo.currency ?? ""}`} status={cargo.status} />
            ))}
          </DataPanel>
        </section>
      )}

      {activeSection === "documents" && canAccessSection("documents") && (
        <section className="workspace-grid">
          <FormPanel title="Добавить документ" onSubmit={createDocument}>
            <SelectInput name="targetType" label="Объект" items={[["VESSEL", "Судно"], ["VOYAGE", "Рейс"]]} required />
            <SelectInput name="targetId" label="Целевой объект" items={[...data.vessels.map((item) => [item.id, item.name] as [string, string]), ...data.voyages.map((item) => [item.id, item.voyageNumber] as [string, string])]} required />
            <TextInput name="title" label="Название" required />
            <TextInput name="documentType" label="Тип документа" defaultValue="VESSEL_CERTIFICATE" required />
            <TextInput name="filePath" label="Имя файла" defaultValue="/documents/certificate.txt" required />
            <label className="field">
              <span>Содержимое</span>
              <textarea name="content" defaultValue="HarborFlow document content" />
            </label>
            <SubmitButton loading={loading}>Добавить документ</SubmitButton>
          </FormPanel>
          <DataPanel title="Документы" empty="Документы пока не созданы">
            {data.documents.map((doc) => (
              <DataRow key={doc.id} title={doc.title} meta={`${doc.documentType} / version ${doc.latestVersion}`} status={doc.status}>
                <button className="row-action" type="button" onClick={() => runAction("Документ скачан", () => downloadDocument(doc.id))}>Скачать</button>
                <button className="row-action" onClick={() => shareDocument(doc.id)}>Создать ссылку</button>
              </DataRow>
            ))}
          </DataPanel>
        </section>
      )}

      {activeSection === "crew" && canAccessSection("crew") && (
        <section className="workspace-grid">
          <div className="form-stack">
            <FormPanel title="Добавить члена экипажа" onSubmit={createCrewMember}>
              <TextInput name="fullName" label="ФИО" required />
              <TextInput name="rankCode" label="Должность" defaultValue="CAPTAIN" required />
              <TextInput name="email" label="Email" type="email" />
              <TextInput name="certificateExpiresAt" label="Сертификат действителен до" type="datetime-local" defaultValue={futureDate(365)} required />
              <SubmitButton loading={loading}>Добавить</SubmitButton>
            </FormPanel>
            <FormPanel title="Назначить на судно" onSubmit={assignCrew}>
              <SelectInput name="crewMemberId" label="Член экипажа" items={data.crew.map((item) => [item.id, item.fullName])} required />
              <SelectInput name="vesselId" label="Судно" items={data.vessels.map((item) => [item.id, item.name])} required />
              <TextInput name="assignedFrom" label="Дата назначения" type="datetime-local" defaultValue={futureDate(0)} required />
              <SubmitButton loading={loading}>Назначить</SubmitButton>
            </FormPanel>
          </div>
          <div className="form-stack">
            <DataPanel title="Экипаж" empty="Экипаж пока не добавлен">
              {data.crew.map((crew) => (
                <DataRow key={crew.id} title={crew.fullName} meta={`${crew.rankCode} / ${crew.email ?? "-"}`} status={crew.status} />
              ))}
            </DataPanel>
            <FormPanel title="Сервисное событие" onSubmit={createMaintenance}>
              <SelectInput name="vesselId" label="Судно" items={data.vessels.map((item) => [item.id, item.name])} required />
              <TextInput name="eventType" label="Тип" defaultValue="INSPECTION" required />
              <TextInput name="scheduledAt" label="Дата" type="datetime-local" defaultValue={futureDate(7)} required />
              <TextInput name="notes" label="Заметки" />
              <SubmitButton loading={loading}>Создать</SubmitButton>
            </FormPanel>
            <DataPanel title="Обслуживание" empty="Сервисные события пока не созданы">
              {data.maintenance.map((item) => (
                <DataRow key={item.id} title={item.eventType} meta={findVessel(data.vessels, item.vesselId)?.name ?? "Судно"} status={item.status}>
                  {item.status !== "COMPLETED" && <button className="row-action" onClick={() => completeMaintenance(item.id)}>Закрыть</button>}
                </DataRow>
              ))}
            </DataPanel>
          </div>
        </section>
      )}

      {activeSection === "access" && canAccessSection("access") && (
        <section className="workspace-grid">
          <FormPanel title="Создать временную ссылку" onSubmit={createAccessLink}>
            <SelectInput name="targetType" label="Тип объекта" items={[["VOYAGE", "Рейс"], ["DOCUMENT", "Документ"], ["CARGO", "Груз"]]} required />
            <SelectInput name="targetId" label="Объект" items={[
              ...data.voyages.map((item) => [item.id, `Рейс ${item.voyageNumber}`] as [string, string]),
              ...data.documents.map((item) => [item.id, `Документ ${item.title}`] as [string, string]),
              ...data.cargo.map((item) => [item.id, `Груз ${item.customerName}`] as [string, string])
            ]} required />
            <SelectInput name="linkType" label="Назначение" items={[["VOYAGE_STATUS", "Статус рейса"], ["DOCUMENT_SHARE", "Документ"], ["CARGO_TRACKING", "Отслеживание груза"], ["CLIENT_SHIPMENT_ACCESS", "Клиентский доступ"]]} required />
            <TwoColumns>
              <TextInput name="expiresAt" label="Действует до" type="datetime-local" defaultValue={futureDate(7)} required />
              <TextInput name="maxUses" label="Лимит использований" type="number" defaultValue="5" required />
            </TwoColumns>
            <SubmitButton loading={loading}>Создать ссылку</SubmitButton>
          </FormPanel>
          <DataPanel title="Клиентские токены" empty="Создайте груз или документ для получения токена">
            {data.cargo.filter((item) => item.trackingToken).map((item) => (
              <DataRow key={item.id} title={item.customerName} meta="Груз доступен клиенту по tracking token" status={item.status} />
            ))}
          </DataPanel>
          <DataPanel title="Access Links" empty="No access links created yet">
            {data.accessLinks.map((link) => (
              <DataRow key={link.id} title={link.linkType} meta={`${link.targetType} / uses ${link.usedCount}/${link.maxUses}`} status={link.status}>
                <a className="row-action" href={`/api/v1/access/${link.token}`} target="_blank" rel="noreferrer">Open</a>
              </DataRow>
            ))}
          </DataPanel>
        </section>
      )}

      {activeSection === "reports" && canAccessSection("reports") && (
        <section className="workspace-grid">
          <FormPanel title="Создать отчет" onSubmit={createReport}>
            <SelectInput name="exportType" label="Тип отчета" items={[["VOYAGE_SUMMARY", "Сводка рейса"], ["CARGO_MANIFEST", "Манифест груза"], ["MAINTENANCE_HISTORY", "История обслуживания"]]} required />
            <SelectInput name="targetType" label="Объект" items={[["VOYAGE", "Рейс"], ["VESSEL", "Судно"]]} required />
            <SelectInput name="targetId" label="Целевой объект" items={[...data.voyages.map((item) => [item.id, item.voyageNumber] as [string, string]), ...data.vessels.map((item) => [item.id, item.name] as [string, string])]} required />
            <SelectInput name="outputFormat" label="Формат" items={[["TXT", "TXT"], ["CSV", "CSV"], ["PDF", "PDF"]]} />
            <SubmitButton loading={loading}>Запросить отчет</SubmitButton>
          </FormPanel>
          <DataPanel title="Отчеты текущей сессии" empty="Отчеты пока не запрошены">
            {data.reports.map((report) => (
              <DataRow key={report.id} title={report.exportType} meta={`${report.targetType} / ${report.outputFormat ?? "TXT"}`} status={report.status}>
                {report.downloadToken && <a className="row-action" href={`/api/v1/reports/download/${report.downloadToken}`}>Скачать</a>}
              </DataRow>
            ))}
          </DataPanel>
        </section>
      )}

      {activeSection === "integration" && canAccessSection("integration") && (
        <section className="workspace-grid">
          <FormPanel title="Принять импортный payload" onSubmit={createIntegrationPayload}>
            <TextInput name="sourceCode" label="Источник" defaultValue="marine-feed" required />
            <SelectInput name="entityType" label="Тип данных" items={[["VESSEL", "Судно"], ["VOYAGE", "Рейс"], ["CARGO", "Груз"], ["DOCUMENT", "Документ"]]} required />
            <TextInput name="externalId" label="Внешний ID" defaultValue={`external-${randomSuffix()}`} />
            <label className="field">
              <span>JSON payload</span>
              <textarea name="payload" defaultValue={'{"name":"Imported Vessel","type":"CONTAINER"}'} />
            </label>
            <SubmitButton loading={loading}>Принять импорт</SubmitButton>
          </FormPanel>
          <DataPanel title="Назначение импорта" empty="">
            <DataRow title="Payload intake" meta="Внешние данные сохраняются и обрабатываются асинхронно" status="Готово" />
            <DataRow title="Policy driven" meta="Разные источники могут иметь разные правила обработки" status="Готово" />
            <DataRow title="Replay ready" meta="Payload можно переобработать операционно" status="Готово" />
          </DataPanel>
          <DataPanel title="Integration Payloads" empty="No payloads received yet">
            {data.integrationPayloads.map((payload) => (
              <DataRow key={payload.id} title={`${payload.sourceCode} / ${payload.entityType}`} meta={payload.externalId ?? payload.id} status={payload.processingStatus} />
            ))}
          </DataPanel>
        </section>
      )}

      {activeSection === "members" && canAccessSection("members") && (
        <section className="workspace-grid">
          <FormPanel title="Добавить участника" onSubmit={addOrganizationMember}>
            <TextInput name="email" label="Email" type="email" required />
            <TextInput name="username" label="Имя пользователя" required />
            <SelectInput name="roleCode" label="Роль" items={roleOptions} required />
            <SubmitButton loading={loading}>Добавить участника</SubmitButton>
          </FormPanel>
          <DataPanel title="Участники и роли" empty="Участники пока не добавлены">
            {members.map((member) => (
              <DataRow key={`${member.userId}-${member.roleCode}`} title={member.email} meta={member.userId} status={member.roleCode} />
            ))}
          </DataPanel>
        </section>
      )}

      {selectedOrg && !canAccessSection(activeSection) && (
        <section className="panel denied-panel">
          <h2>Недостаточно прав</h2>
          <p>Этот раздел скрыт для ваших текущих ролей в выбранной организации.</p>
        </section>
      )}
    </DashboardShell>
  );
}

function FormPanel({ title, onSubmit, children, compact = false }: { title: string; onSubmit: (event: FormEvent<HTMLFormElement>) => void; children: React.ReactNode; compact?: boolean }) {
  return (
    <form className={`panel form-panel ${compact ? "panel-compact" : ""}`} onSubmit={onSubmit}>
      <h2>{title}</h2>
      {children}
    </form>
  );
}

function TextInput(props: React.InputHTMLAttributes<HTMLInputElement> & { label: string; name: string }) {
  const { label, ...inputProps } = props;
  return (
    <label className="field">
      <span>{label}</span>
      <input {...inputProps} />
    </label>
  );
}

function SelectInput({ label, name, items, required = false }: { label: string; name: string; items: [string, string][]; required?: boolean }) {
  return (
    <label className="field">
      <span>{label}</span>
      <select name={name} required={required}>
        <option value="">Выберите</option>
        {items.map(([value, title]) => (
          <option key={value} value={value}>{title}</option>
        ))}
      </select>
    </label>
  );
}

function SubmitButton({ children, loading }: { children: React.ReactNode; loading: boolean }) {
  return <button className="button button-primary" disabled={loading}>{loading ? "Выполняется..." : children}</button>;
}

function TwoColumns({ children }: { children: React.ReactNode }) {
  return <div className="two-columns">{children}</div>;
}

function DataPanel({ title, empty, children }: { title: string; empty: string; children: React.ReactNode }) {
  const items = Array.isArray(children) ? children.filter(Boolean) : children;
  const isEmpty = Array.isArray(items) ? items.length === 0 : !items;
  return (
    <section className="panel data-panel">
      <h2>{title}</h2>
      <div className="data-list">
        {isEmpty ? <p className="empty-state">{empty}</p> : children}
      </div>
    </section>
  );
}

function DataRow({ title, meta, status, children }: { title: string; meta: string; status: string; children?: React.ReactNode }) {
  return (
    <div className="data-row">
      <div>
        <strong>{title}</strong>
        <span>{meta}</span>
      </div>
      <div className="row-actions">
        {children}
        <small>{status}</small>
      </div>
    </div>
  );
}

function Metric({ title, value }: { title: string; value: number }) {
  return (
    <article className="metric-card">
      <span>{title}</span>
      <strong>{value}</strong>
    </article>
  );
}

function NoticeView({ notice }: { notice: Notice | null }) {
  if (!notice) {
    return null;
  }
  return <div className={`notice notice-${notice.kind}`}>{notice.message}</div>;
}

function findVessel(vessels: Vessel[], id: string) {
  return vessels.find((vessel) => vessel.id === id);
}

function formatDate(value: string) {
  return new Intl.DateTimeFormat("ru-RU", {
    day: "2-digit",
    month: "2-digit",
    year: "numeric"
  }).format(new Date(value));
}

function encodeBase64(value: string) {
  const bytes = new TextEncoder().encode(value);
  let binary = "";
  bytes.forEach((byte) => {
    binary += String.fromCharCode(byte);
  });
  return btoa(binary);
}

function normalizeSlug(value: string) {
  return value
    .trim()
    .toLowerCase()
    .replace(/[^a-z0-9-]+/g, "-")
    .replace(/-+/g, "-")
    .replace(/^-|-$/g, "")
    .slice(0, 64);
}
