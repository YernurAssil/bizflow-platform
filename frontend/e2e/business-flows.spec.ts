import { expect, Page, test } from '@playwright/test';

async function login(page: Page, username: string, password: string): Promise<void> {
  await page.goto('/login');
  await page.getByLabel('Логин').fill(username);
  await page.getByLabel('Пароль', { exact: true }).fill(password);
  await page.getByRole('button', { name: 'Войти' }).click();
  await expect(page).toHaveURL(/dashboard/);
}

test('неверный пароль показывает обобщённое сообщение', async ({ page }) => {
  await page.goto('/login');
  await page.getByLabel('Логин').fill('employee');
  await page.getByLabel('Пароль', { exact: true }).fill('wrong-password');
  await page.getByRole('button', { name: 'Войти' }).click();
  await expect(page.getByText('Неверный логин или пароль')).toBeVisible();
});

test('сотрудник видит дашборд и не видит администрирование', async ({ page }) => {
  await login(page, 'employee', 'Employee123!');
  await expect(page.getByText('Выручка по дням')).toBeVisible();
  await expect(page.getByRole('link', { name: 'Пользователи и роли' })).toHaveCount(0);
});

test('оформление заказа через интерфейс', async ({ page }) => {
  await login(page, 'employee', 'Employee123!');
  await page.getByRole('link', { name: 'Заказы' }).first().click();
  await page.getByRole('button', { name: 'Новый заказ' }).click();
  await page.getByLabel('Клиент').click();
  await page.getByRole('option').first().click();
  await page.getByLabel(/Добавить товар/).fill('FOD');
  await page.getByRole('option').first().click();
  await page.getByRole('button', { name: 'Сохранить заказ' }).click();
  await expect(page.getByRole('heading', { name: /Заказ ORD-/ })).toBeVisible();
});

test('менеджер открывает конструктор и выполняет пробный прогон процесса', async ({ page }) => {
  await login(page, 'manager', 'Manager123!');
  await page.goto('/workflows');
  await page.getByText('Согласование крупных заказов').click();
  await expect(page.locator('app-process-canvas .node')).toHaveCount(9);
  await page.getByRole('button', { name: 'Проверить' }).click();
  await expect(page.getByText('Ошибок не найдено')).toBeVisible();
  await page.getByRole('button', { name: 'Тест-прогон' }).click();
  await page.getByRole('button', { name: 'Запустить' }).click();
  await expect(page.getByText(/Условие: ДА/)).toBeVisible();
});
