import { api, getErrorMessage } from '../api.js';
import { t } from '../i18n.js';
import {
  icon,
  esc,
  avatar,
  openModal,
  confirmDialog,
  toast,
  emptyState,
  errorState,
  loadingState,
  debounce,
  setButtonLoading,
  clearFieldErrors,
  showFormAlert,
  applyFieldErrors,
  pluralRu,
} from '../ui.js';
import { canSchedule, isAdmin } from '../store.js';
import { openBooking } from './appointments.js';

const state = {
  query: '',
  specializationId: '',
};

let specializationsCache = [];

function doctorCard(doctor, callbacks) {
  const inactive = !doctor.active;
  return `
    <article class="card doctor-card">
      <div class="doctor-card-top">
        ${avatar(doctor.fullName)}
        <div class="doctor-name">
          <strong>${esc(doctor.fullName)}</strong>
          <small>${esc(doctor.specializationName)}</small>
        </div>
        ${inactive
          ? `<span class="badge badge-inactive doctor-status">${t('Неактивен')}</span>`
          : `<span class="badge badge-active doctor-status">${t('Активен')}</span>`}
      </div>
      <p class="doctor-bio">${esc(doctor.bio || t('Описание специалиста пока не заполнено.'))}</p>
      <div class="doctor-info">
        <div class="doctor-info-row">${icon('building')}<span>${t('Кабинет')} ${esc(doctor.office || '—')}</span></div>
        <div class="doctor-info-row">${icon('phone')}<span>${esc(doctor.phone || '—')}</span></div>
        <div class="doctor-info-row">${icon('mail')}<span>${esc(doctor.email || '—')}</span></div>
      </div>
      <div class="doctor-card-foot">
        ${canSchedule() && doctor.active
          ? `<button type="button" class="btn btn-primary btn-sm" data-book="${doctor.id}">${icon('plus')}<span>${t('Записаться')}</span></button>`
          : ''}
        <button type="button" class="btn btn-secondary btn-sm" data-profile="${doctor.id}">${icon('eye')}<span>${t('Профиль')}</span></button>
        ${isAdmin()
          ? `<button type="button" class="icon-action" data-edit="${doctor.id}" title="${t('Редактировать врача')}" aria-label="${t('Редактировать врача')}">${icon('edit')}</button>`
          : ''}
      </div>
    </article>
  `;
}

export async function render(root, ctx) {
  root.innerHTML = `
    <div class="stack">
      <div class="page-toolbar">
        <div class="search-box">
          ${icon('search')}
          <input class="input" type="search" id="doctor-search" placeholder="${t('Поиск по имени или специализации')}" value="${esc(state.query)}">
        </div>
        <select class="select" id="doctor-specialization" style="min-width:200px">
          <option value="">${t('Все специализации')}</option>
        </select>
        <div class="spacer"></div>
        <button type="button" class="btn btn-secondary btn-icon" id="doctor-refresh" title="${t('Обновить')}">${icon('refresh')}</button>
        ${isAdmin()
          ? `<button type="button" class="btn btn-secondary" id="account-invitation">${icon('user-plus')}<span>${t('Создать приглашение')}</span></button>
             <button type="button" class="btn btn-primary" id="doctor-new">${icon('user-plus')}<span>${t('Добавить врача')}</span></button>`
          : ''}
      </div>
      <div class="section-head">
        <div>
          <h3>${t('Специалисты клиники')}</h3>
          <p data-count>${t('Загружаем список врачей…')}</p>
        </div>
      </div>
      <div data-grid>${loadingState(t('Загружаем врачей…'))}</div>
    </div>
  `;

  const grid = root.querySelector('[data-grid]');
  const countContainer = root.querySelector('[data-count]');
  const searchInput = root.querySelector('#doctor-search');
  const specializationSelect = root.querySelector('#doctor-specialization');

  try {
    specializationsCache = await api.specializations.list();
    specializationSelect.innerHTML = `
      <option value="">${t('Все специализации')}</option>
      ${specializationsCache.map((item) => `
        <option value="${item.id}" ${String(item.id) === String(state.specializationId) ? 'selected' : ''}>${esc(item.name)}</option>
      `).join('')}
    `;
  } catch {
    specializationsCache = [];
  }

  const load = async () => {
    grid.innerHTML = loadingState(t('Загружаем врачей…'));
    try {
      const doctors = await api.doctors.list({
        query: state.query || undefined,
        specializationId: state.specializationId || undefined,
      });
      countContainer.textContent = doctors.length
        ? t('{0} {1} найдено', [doctors.length, pluralRu(doctors.length, ['специалист', 'специалиста', 'специалистов'])])
        : t('Ничего не найдено');
      if (doctors.length === 0) {
        grid.innerHTML = `
          <div class="card">
            ${emptyState({
              iconName: 'doctors',
              title: t('Врачи не найдены'),
              text: t('Измените поисковый запрос или выберите другую специализацию.'),
              action: isAdmin()
                ? `<button type="button" class="btn btn-primary btn-sm" data-new>${icon('user-plus')}<span>${t('Добавить врача')}</span></button>`
                : '',
            })}
          </div>
        `;
      } else {
        grid.innerHTML = `<div class="doctor-grid">${doctors.map((doctor) => doctorCard(doctor)).join('')}</div>`;
      }
      bindActions(doctors);
    } catch (error) {
      grid.innerHTML = errorState(getErrorMessage(error));
      countContainer.textContent = t('Ошибка загрузки');
      grid.querySelector('[data-retry]')?.addEventListener('click', load);
    }
  };

  const bindActions = (doctors) => {
    grid.querySelectorAll('[data-book]').forEach((button) => {
      button.addEventListener('click', () => openBooking({
        doctorId: Number(button.dataset.book),
        onDone: load,
      }));
    });
    grid.querySelectorAll('[data-profile]').forEach((button) => {
      button.addEventListener('click', () => {
        const doctor = doctors.find((item) => Number(item.id) === Number(button.dataset.profile));
        if (doctor) openDoctorProfile(doctor, load);
      });
    });
    grid.querySelectorAll('[data-edit]').forEach((button) => {
      button.addEventListener('click', () => {
        const doctor = doctors.find((item) => Number(item.id) === Number(button.dataset.edit));
        if (doctor) openDoctorForm({ doctor, onDone: load });
      });
    });
    grid.querySelectorAll('[data-new]').forEach((button) => {
      button.addEventListener('click', () => openDoctorForm({ onDone: load }));
    });
  };

  searchInput.addEventListener('input', debounce(() => {
    state.query = searchInput.value.trim();
    load();
  }, 350));
  specializationSelect.addEventListener('change', () => {
    state.specializationId = specializationSelect.value;
    load();
  });
  root.querySelector('#doctor-refresh').addEventListener('click', load);
  root.querySelector('#doctor-new')?.addEventListener('click', () => openDoctorForm({ onDone: load }));
  root.querySelector('#account-invitation')?.addEventListener('click', openInvitationForm);

  await load();
}

function openInvitationForm() {
  const formId = `invitation-form-${Date.now()}`;
  const activeSpecializations = specializationsCache.filter((item) => item.active);
  const modal = openModal({
    title: t('Создать приглашение'),
    subtitle: t('Код одноразовый и действует 7 дней. Передайте его сотруднику безопасным способом.'),
    size: 'lg',
    body: `
      <form id="${formId}" class="modal-enter" novalidate>
        <div class="form-alert hidden" data-form-alert role="alert"></div>
        <div class="field">
          <label for="${formId}-role">${t('Роль *')}</label>
          <select class="select" id="${formId}-role" name="role" required>
            <option value="ADMIN">${t('Админ')}</option>
            <option value="DOCTOR">${t('Доктор')}</option>
            <option value="RECEPTIONIST">${t('Регистратор')}</option>
          </select>
        </div>
        <div class="field" data-invitation-name>
          <label for="${formId}-fullName">${t('ФИО сотрудника *')}</label>
          <input class="input" id="${formId}-fullName" name="fullName" maxlength="120">
        </div>
        <div class="form-grid hidden" data-invitation-doctor-fields>
          <div class="field">
            <label for="${formId}-firstName">${t('Имя *')}</label>
            <input class="input" id="${formId}-firstName" name="firstName" maxlength="80">
          </div>
          <div class="field">
            <label for="${formId}-lastName">${t('Фамилия *')}</label>
            <input class="input" id="${formId}-lastName" name="lastName" maxlength="80">
          </div>
          <div class="field">
            <label for="${formId}-middleName">${t('Отчество')}</label>
            <input class="input" id="${formId}-middleName" name="middleName" maxlength="80">
          </div>
          <div class="field">
            <label for="${formId}-specializationId">${t('Специализация *')}</label>
            <select class="select" id="${formId}-specializationId" name="specializationId">
              <option value="">${t('Выберите специализацию')}</option>
              ${activeSpecializations.map((item) => `
                <option value="${item.id}">${esc(item.name)}</option>
              `).join('')}
            </select>
          </div>
          <div class="field">
            <label for="${formId}-email">Email *</label>
            <input class="input" type="email" id="${formId}-email" name="email" maxlength="160">
          </div>
          <div class="field">
            <label for="${formId}-phone">${t('Телефон *')}</label>
            <input class="input" id="${formId}-phone" name="phone" maxlength="30">
          </div>
          <div class="field">
            <label for="${formId}-office">${t('Кабинет *')}</label>
            <input class="input" id="${formId}-office" name="office" maxlength="30">
          </div>
        </div>
        <div class="hidden" data-invitation-result>
          <div class="form-alert form-alert-success">${t('Сохраните код и передайте его сотруднику. Повторно посмотреть код будет нельзя.')}</div>
          <label class="field">
            <span class="field-label">${t('Одноразовый код приглашения')}</span>
            <input class="input" data-invitation-code readonly>
          </label>
          <p class="hint">${t('Срок действия: {0}', ['7 дней'])}</p>
        </div>
      </form>
    `,
    footer: `
      <button type="button" class="btn btn-secondary" data-cancel>${t('Отмена')}</button>
      <button type="submit" form="${formId}" class="btn btn-primary" data-submit>${t('Создать код')}</button>
    `,
  });

  const form = modal.body.querySelector('form');
  const roleSelect = form.elements.namedItem('role');
  const nameFields = form.querySelector('[data-invitation-name]');
  const doctorFields = form.querySelector('[data-invitation-doctor-fields]');
  const result = form.querySelector('[data-invitation-result]');
  const submitButton = modal.footer.querySelector('[data-submit]');
  const updateFields = () => {
    const isDoctor = roleSelect.value === 'DOCTOR';
    nameFields.classList.toggle('hidden', isDoctor);
    doctorFields.classList.toggle('hidden', !isDoctor);
    nameFields.querySelector('input').disabled = isDoctor;
    doctorFields.querySelectorAll('input, select').forEach((input) => {
      input.disabled = !isDoctor;
    });
  };
  roleSelect.addEventListener('change', updateFields);
  updateFields();
  modal.footer.querySelector('[data-cancel]').addEventListener('click', () => modal.close());

  form.addEventListener('submit', async (event) => {
    event.preventDefault();
    clearFieldErrors(form);
    const role = roleSelect.value;
    const payload = { role };
    if (role === 'DOCTOR') {
      payload.firstName = form.elements.namedItem('firstName').value.trim();
      payload.lastName = form.elements.namedItem('lastName').value.trim();
      payload.middleName = form.elements.namedItem('middleName').value.trim() || null;
      payload.specializationId = Number(form.elements.namedItem('specializationId').value);
      payload.email = form.elements.namedItem('email').value.trim();
      payload.phone = form.elements.namedItem('phone').value.trim();
      payload.office = form.elements.namedItem('office').value.trim();
      if (!payload.firstName || !payload.lastName || !payload.specializationId
          || !payload.email || !payload.phone || !payload.office) {
        showFormAlert(form, t('Заполните обязательные поля формы'));
        return;
      }
    } else {
      payload.fullName = form.elements.namedItem('fullName').value.trim();
      if (!payload.fullName) {
        showFormAlert(form, t('Заполните обязательные поля формы'));
        return;
      }
    }

    setButtonLoading(submitButton, true, t('Создаём…'));
    let invitationCreated = false;
    try {
      const invitation = await api.auth.createInvitation(payload);
      form.querySelector('[data-invitation-code]').value = invitation.code;
      result.classList.remove('hidden');
      submitButton.innerHTML = `<span>${t('Код создан')}</span>`;
      submitButton.disabled = true;
      invitationCreated = true;
    } catch (error) {
      applyFieldErrors(form, error.fieldErrors);
      showFormAlert(form, getErrorMessage(error));
    } finally {
      if (!invitationCreated) setButtonLoading(submitButton, false);
    }
  });
}

function openDoctorProfile(doctor, onDone) {
  const modal = openModal({
    title: doctor.fullName,
    subtitle: t('{0} · кабинет {1}', [doctor.specializationName, doctor.office || '—']),
    size: 'lg',
    body: `
      <div class="flex items-center gap-12 mb-16">
        ${avatar(doctor.fullName, 'avatar-lg')}
        <div>
          <div class="cell-main">${esc(doctor.fullName)}</div>
          <div class="cell-sub">${esc(doctor.specializationName)}</div>
        </div>
        ${doctor.active
          ? `<span class="badge badge-active" style="margin-left:auto">${t('Активен')}</span>`
          : `<span class="badge badge-inactive" style="margin-left:auto">${t('Неактивен')}</span>`}
      </div>
      <div class="detail-grid">
        <div class="detail-item">
          <span class="detail-label">${t('Специализация')}</span>
          <span class="detail-value">${esc(doctor.specializationName)}</span>
        </div>
        <div class="detail-item">
          <span class="detail-label">${t('Кабинет')}</span>
          <span class="detail-value">${esc(doctor.office || '—')}</span>
        </div>
        <div class="detail-item">
          <span class="detail-label">${t('Телефон')}</span>
          <span class="detail-value">${doctor.phone ? `<a class="link-button" href="tel:${esc(doctor.phone.replace(/[^+0-9]/g, ''))}">${esc(doctor.phone)}</a>` : '—'}</span>
        </div>
        <div class="detail-item">
          <span class="detail-label">Email</span>
          <span class="detail-value">${doctor.email ? `<a class="link-button" href="mailto:${esc(doctor.email)}">${esc(doctor.email)}</a>` : '—'}</span>
        </div>
      </div>
      <div class="mt-16">
        <span class="detail-label">${t('О специалисте')}</span>
        <div class="detail-note">${esc(doctor.bio || t('Описание пока не заполнено.'))}</div>
      </div>
    `,
    footer: `
      <span class="spacer"></span>
      ${isAdmin() ? `<button type="button" class="btn btn-secondary" data-edit>${icon('edit')}<span>${t('Редактировать')}</span></button>` : ''}
      ${canSchedule() && doctor.active ? `<button type="button" class="btn btn-primary" data-book>${icon('plus')}<span>${t('Записаться')}</span></button>` : ''}
      <button type="button" class="btn btn-secondary" data-close>${t('Закрыть')}</button>
    `,
  });

  modal.footer.querySelector('[data-close]').addEventListener('click', () => modal.close());
  modal.footer.querySelector('[data-book]')?.addEventListener('click', () => {
    modal.close();
    openBooking({ doctorId: doctor.id, onDone });
  });
  modal.footer.querySelector('[data-edit]')?.addEventListener('click', () => {
    modal.close();
    openDoctorForm({ doctor, onDone });
  });
}

function openDoctorForm({ doctor = null, onDone = null } = {}) {
  const isEdit = Boolean(doctor);
  const formId = `doctor-form-${Date.now()}`;
  const modal = openModal({
    title: isEdit ? t('Редактировать врача') : t('Новый врач'),
    subtitle: isEdit ? doctor.fullName : t('Создайте профиль специалиста и учётную запись'),
    size: 'lg',
    body: `
      <form id="${formId}" class="modal-enter" novalidate>
        <div class="form-alert hidden" data-form-alert role="alert"></div>
        <div class="form-grid">
          <div class="field">
            <label for="${formId}-firstName">${t('Имя *')}</label>
            <input class="input" id="${formId}-firstName" name="firstName" maxlength="80" required value="${esc(doctor?.firstName || '')}">
          </div>
          <div class="field">
            <label for="${formId}-lastName">${t('Фамилия *')}</label>
            <input class="input" id="${formId}-lastName" name="lastName" maxlength="80" required value="${esc(doctor?.lastName || '')}">
          </div>
          <div class="field span-2">
            <label for="${formId}-middleName">${t('Отчество')}</label>
            <input class="input" id="${formId}-middleName" name="middleName" maxlength="80" value="${esc(doctor?.middleName || '')}">
          </div>
          <div class="field">
            <label for="${formId}-specializationId">${t('Специализация *')}</label>
            <select class="select" id="${formId}-specializationId" name="specializationId" required>
              <option value="">${t('Выберите специализацию')}</option>
              ${specializationsCache.map((item) => `
                <option value="${item.id}" ${Number(item.id) === Number(doctor?.specializationId) ? 'selected' : ''}>
                  ${esc(item.name)}${item.active ? '' : ` ${t('(неактивна)')}`}
                </option>
              `).join('')}
            </select>
          </div>
          <div class="field">
            <label for="${formId}-office">${t('Кабинет *')}</label>
            <input class="input" id="${formId}-office" name="office" maxlength="30" required value="${esc(doctor?.office || '')}" placeholder="${t('Например, 201')}">
          </div>
          <div class="field">
            <label for="${formId}-email">Email *</label>
            <input class="input" type="email" id="${formId}-email" name="email" maxlength="160" required value="${esc(doctor?.email || '')}">
          </div>
          <div class="field">
            <label for="${formId}-phone">${t('Телефон *')}</label>
            <input class="input" id="${formId}-phone" name="phone" maxlength="25" required value="${esc(doctor?.phone || '')}" placeholder="+7 (727) 120-20-01">
          </div>
          ${isEdit ? `
            <div class="field span-2">
              <div class="check-row">
                <input class="checkbox" type="checkbox" id="${formId}-active" name="active" ${doctor.active ? 'checked' : ''}>
                <label class="check-label" for="${formId}-active">${t('Врач ведёт приём (учётная запись активна)')}</label>
              </div>
            </div>
          ` : `
            <div class="field">
              <label for="${formId}-username">${t('Логин *')}</label>
              <input class="input" id="${formId}-username" name="username" maxlength="60" required placeholder="doctor.ivanov" autocomplete="off">
              <span class="hint">${t('4–60 символов: латиница, цифры, точка, дефис, подчёркивание')}</span>
            </div>
            <div class="field">
              <label for="${formId}-password">${t('Пароль *')}</label>
              <input class="input" type="password" id="${formId}-password" name="password" minlength="8" maxlength="100" required autocomplete="new-password">
              <span class="hint">${t('Не менее 8 символов')}</span>
            </div>
          `}
          ${[['bio', 'bioRu'], ['bioKk', 'bioKk'], ['bioEn', 'bioEn']].map(([name, key], index) => `
          <div class="field span-2">
            <label for="${formId}-${name}">${t('О специалисте')} (${['RU', 'KZ', 'EN'][index]})</label>
            <textarea class="textarea" id="${formId}-${name}" name="${name}" maxlength="1000">${esc(doctor?.[key] || '')}</textarea>
          </div>`).join('')}
        </div>
      </form>
    `,
    footer: `
      <span class="spacer"></span>
      ${isEdit ? `<button type="button" class="btn btn-danger-soft" data-delete>${icon('trash')}<span>${t('Удалить')}</span></button>` : ''}
      <button type="button" class="btn btn-secondary" data-cancel>${t('Отмена')}</button>
      <button type="submit" form="${formId}" class="btn btn-primary" data-submit>
        ${icon('check')}<span>${isEdit ? t('Сохранить') : t('Создать врача')}</span>
      </button>
    `,
  });

  const form = modal.body.querySelector('form');
  const submitButton = modal.footer.querySelector('[data-submit]');
  modal.footer.querySelector('[data-cancel]').addEventListener('click', () => modal.close());

  form.addEventListener('submit', async (event) => {
    event.preventDefault();
    clearFieldErrors(form);
    const values = {
      firstName: form.elements.namedItem('firstName').value.trim(),
      lastName: form.elements.namedItem('lastName').value.trim(),
      specializationId: Number(form.elements.namedItem('specializationId').value),
      email: form.elements.namedItem('email').value.trim(),
      phone: form.elements.namedItem('phone').value.trim(),
      office: form.elements.namedItem('office').value.trim(),
      middleName: form.elements.namedItem('middleName').value.trim() || null,
      bio: form.elements.namedItem('bio').value.trim() || null,
      bioKk: form.elements.namedItem('bioKk').value.trim() || null,
      bioEn: form.elements.namedItem('bioEn').value.trim() || null,
    };
    if (!values.firstName || !values.lastName || !values.specializationId || !values.email || !values.phone || !values.office) {
      showFormAlert(form, t('Заполните обязательные поля формы'));
      return;
    }

    let payload = values;
    if (isEdit) {
      payload = { ...values, active: form.elements.namedItem('active').checked };
    } else {
      const username = form.elements.namedItem('username').value.trim();
      const password = form.elements.namedItem('password').value;
      if (!username || password.length < 8) {
        showFormAlert(form, t('Укажите логин и пароль не короче 8 символов'));
        return;
      }
      payload = { ...values, username, password };
    }

    setButtonLoading(submitButton, true, isEdit ? t('Сохраняем…') : t('Создаём…'));
    try {
      const saved = isEdit
        ? await api.doctors.update(doctor.id, payload)
        : await api.doctors.create(payload);
      modal.close();
      toast(isEdit ? t('Профиль врача обновлён') : t('Врач «{0}» добавлен', [saved.fullName]), 'success');
      onDone?.(saved);
    } catch (error) {
      applyFieldErrors(form, error.fieldErrors);
      showFormAlert(form, getErrorMessage(error));
    } finally {
      setButtonLoading(submitButton, false);
    }
  });

  modal.footer.querySelector('[data-delete]')?.addEventListener('click', async () => {
    const confirmed = await confirmDialog({
      title: t('Удалить врача?'),
      message: t('Профиль «{0}» и его учётная запись будут удалены. Если у врача есть приёмы, удаление невозможно — отключите его вместо этого.', [doctor.fullName]),
      confirmText: t('Удалить'),
      cancelText: t('Отмена'),
    });
    if (!confirmed) {
      return;
    }
    try {
      await api.doctors.remove(doctor.id);
      modal.close();
      toast(t('Профиль «{0}» удалён', [doctor.fullName]), 'success');
      onDone?.();
    } catch (error) {
      showFormAlert(form, getErrorMessage(error));
    }
  });
}
