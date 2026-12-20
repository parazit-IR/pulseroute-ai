import { test, expect } from '@playwright/test';
import path from 'node:path';

const SCREENSHOT_DIR = path.resolve(__dirname, '../../../reports/screenshots');

test.describe('PulseRoute AI — Enterprise Bilingual Operations & HITL Crisis Journey', () => {
  test('Full operational journey: Login, RTL/LTR Dashboard, Map, Forecasting, OR-Tools, AI/RAG, Manager Approval & Audit', async ({ page }) => {
    await page.goto('/');

    // If login screen is shown, authenticate as Logistics Manager
    const usernameInput = page.locator('input[name="username"], input[type="text"]').first();
    if (await usernameInput.isVisible({ timeout: 5000 }).catch(() => false)) {
      const passwordInput = page.locator('input[type="password"]').first();
      if (await passwordInput.isVisible().catch(() => false)) {
        await page.screenshot({ path: path.join(SCREENSHOT_DIR, '01-login.png'), fullPage: true });
        await usernameInput.fill('manager');
        await passwordInput.fill('Manager@1234');
        await page.locator('button[type="submit"]').first().click();
      }
    }

    // Wait for main dashboard shell and profile indicator
    await expect(page.locator('body')).toContainText(/PulseRoute|پالس|DEMO|LOCAL-AI/i, { timeout: 15000 });
    await page.waitForTimeout(1000);
    await page.screenshot({ path: path.join(SCREENSHOT_DIR, '02-executive-dashboard-rtl.png'), fullPage: true });

    // Verify HTML dir toggle (Persian RTL <-> English LTR)
    const langToggle = page.locator('[data-testid="lang-toggle"], button:has-text("English"), button:has-text("EN"), button:has-text("فارسی")').first();
    if (await langToggle.isVisible().catch(() => false)) {
      await langToggle.click();
      await page.waitForTimeout(600);
      await page.screenshot({ path: path.join(SCREENSHOT_DIR, '03-executive-dashboard-ltr.png'), fullPage: true });
    }

    // Visit key required operational routes and capture verified live screenshots
    const routesToCapture: Array<{ path: string; shot: string }> = [
      { path: '/map', shot: '04-distribution-network-map.png' },
      { path: '/inventory', shot: '05-inventory-monitoring.png' },
      { path: '/forecasting', shot: '06-lightgbm-demand-forecasting.png' },
      { path: '/optimization', shot: '07-ortools-optimization-scenarios.png' },
      { path: '/assistant', shot: '08-ai-assistant-and-rag.png' },
      { path: '/knowledge', shot: '09-knowledge-base-policies.png' },
      { path: '/approvals', shot: '10-human-in-the-loop-approvals.png' },
      { path: '/audit', shot: '11-immutable-audit-logs.png' },
      { path: '/simulation', shot: '12-simulation-control.png' },
      { path: '/providers', shot: '13-pluggable-providers-health.png' },
    ];

    for (const item of routesToCapture) {
      await page.goto(item.path);
      await page.waitForLoadState('networkidle').catch(() => {});
      await page.waitForTimeout(700);
      const bodyText = await page.locator('body').innerText();
      expect(bodyText.length).toBeGreaterThan(40);
      await page.screenshot({ path: path.join(SCREENSHOT_DIR, item.shot), fullPage: true });
    }
  });

  test('RAG-to-Policy Enforcement UI flows: Knowledge Policy Engine, OR-Tools Enforcement, Invalidated Approval & Dashboard Banner', async ({ page }) => {
    const BLOCKED_WAREHOUSE_CODES = ['THR', 'THR-DC', 'SMN'];
    const BLOCKED_WAREHOUSE_SET = new Set(BLOCKED_WAREHOUSE_CODES);
    const PERSIAN_POLICY_TEXT = 'از انبارهای تهران و سمنان هیچ کالایی خارج نشود.';

    await page.goto('/');

    // Authenticate as Logistics Manager if login screen is shown
    const usernameInput = page.locator('input[name="username"], input[type="text"]').first();
    if (await usernameInput.isVisible({ timeout: 5000 }).catch(() => false)) {
      const passwordInput = page.locator('input[type="password"]').first();
      if (await passwordInput.isVisible().catch(() => false)) {
        await usernameInput.fill('manager');
        await passwordInput.fill('Manager@1234');
        await page.locator('button[type="submit"]').first().click();
      }
    }
    await expect(page.locator('[data-testid="active-profile-badge"]').first()).toBeVisible({ timeout: 15000 });

    // 1. /knowledge — Verify POL-EMB-010 Persian text and POLICY-001 metadata
    await page.goto('/knowledge');
    await page.waitForLoadState('networkidle').catch(() => {});

    const policyDocBtn = page.locator('button').filter({ hasText: 'POL-EMB-010' }).first();
    await expect(policyDocBtn).toBeVisible({ timeout: 15000 });
    await policyDocBtn.click();
    await expect(page.locator('body')).toContainText(PERSIAN_POLICY_TEXT);

    const policyRow = page.locator('table tbody tr').filter({ hasText: 'POLICY-001' }).first();
    await expect(policyRow).toBeVisible({ timeout: 15000 });
    await expect(policyRow).toContainText(/MANDATORY/i);
    await expect(policyRow).toContainText(/ACTIVE/i);
    for (const code of BLOCKED_WAREHOUSE_CODES) {
      await expect(policyRow.locator('span', { hasText: new RegExp(`^${code}$`) }).first()).toBeVisible();
    }
    await page.waitForTimeout(400);
    await page.screenshot({
      path: path.join(SCREENSHOT_DIR, '14-knowledge-policy-engine.png'),
      fullPage: true,
    });

    // 2. /optimization — Run Mashhad fixture and verify policy enforcement
    await page.goto('/optimization');
    await page.waitForLoadState('networkidle').catch(() => {});

    const fixtureBtn = page.locator('[data-testid="run-mashhad-fixture-btn"]');
    await expect(fixtureBtn).toBeVisible({ timeout: 15000 });
    await fixtureBtn.click();

    const policyPanel = page.locator('[data-testid="policy-enforcement-panel"]');
    await expect(policyPanel).toBeVisible({ timeout: 30000 });
    await expect(policyPanel.locator('[data-testid="feasibility-badge"]')).toBeVisible();
    await expect(policyPanel).toContainText(/قانون سازمانی|ممنوعیت خروج|blocked|prohibited/i);

    const panelText = await policyPanel.innerText();
    expect(panelText).toMatch(/(?:^|[^A-Z0-9-])THR(?:[^A-Z0-9-]|$)/);
    expect(panelText).toContain('THR-DC');
    expect(panelText).toContain('SMN');

    const allocationsTable = page
      .locator('table')
      .filter({ has: page.locator('th', { hasText: /انبار مبدأ|Source/i }) })
      .first();
    if (await allocationsTable.isVisible().catch(() => false)) {
      const sourceCells = allocationsTable.locator('tbody tr td:first-child');
      const rowCount = await sourceCells.count();
      for (let i = 0; i < rowCount; i++) {
        const sourceCode = (await sourceCells.nth(i).innerText()).trim().toUpperCase();
        expect(BLOCKED_WAREHOUSE_SET.has(sourceCode)).toBe(false);
      }
    }
    await page.waitForTimeout(400);
    await page.screenshot({
      path: path.join(SCREENSHOT_DIR, '15-optimization-policy-enforced.png'),
      fullPage: true,
    });

    // 3. /approvals — Verify REC-MSH-001 is invalidated and Approve is disabled
    await page.goto('/approvals');
    await page.waitForLoadState('networkidle').catch(() => {});

    const recCard = page
      .locator('div.rounded-2xl')
      .filter({ has: page.locator('span', { hasText: /^REC-MSH-001$/ }) })
      .first();
    await expect(recCard).toBeVisible({ timeout: 15000 });
    await expect(recCard.locator('[data-testid="policy-invalidated-banner"]')).toBeVisible();
    const approveBtn = recCard.locator('button', { hasText: /Approve|تأیید و اجرا/i }).first();
    await expect(approveBtn).toBeDisabled();
    await page.waitForTimeout(400);
    await page.screenshot({
      path: path.join(SCREENSHOT_DIR, '16-approvals-policy-invalidated.png'),
      fullPage: true,
    });

    // 4. / (Dashboard) — Verify active-policy-warning-banner in RTL and LTR without hardcoded transfer advice
    await page.goto('/');
    await page.waitForLoadState('networkidle').catch(() => {});

    const verifyDashboardBannerForDir = async (expectedDir: 'rtl' | 'ltr') => {
      const currentDir = await page.locator('html').getAttribute('dir');
      if (currentDir !== expectedDir) {
        const langToggle = page.locator('[data-testid="lang-toggle"]').first();
        await expect(langToggle).toBeVisible();
        await langToggle.click();
        await expect(page.locator('html')).toHaveAttribute('dir', expectedDir);
        await page.waitForTimeout(400);
      }

      const warningBanner = page.locator('[data-testid="active-policy-warning-banner"]');
      await expect(warningBanner).toBeVisible({ timeout: 15000 });
      const bannerText = await warningBanner.innerText();
      expect(bannerText).not.toMatch(
        /از\s*(تهران|سمنان)|تهران\s*و\s*سمنان|from\s+(Tehran|Semnan)|transfer.*(Tehran|Semnan)/i,
      );

      const crisisBanner = page
        .locator('div.rounded-2xl')
        .filter({ hasText: /بحران فعال:|ACTIVE CRISIS:/i })
        .first();
      if (await crisisBanner.isVisible().catch(() => false)) {
        const crisisText = await crisisBanner.innerText();
        expect(crisisText).not.toMatch(/تهران|سمنان|Tehran|Semnan|\bTHR\b|\bSMN\b/i);
      }
    };

    await verifyDashboardBannerForDir('rtl');
    await verifyDashboardBannerForDir('ltr');
  });
});
