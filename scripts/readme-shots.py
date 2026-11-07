"""README screenshots, from the real app with sample data.

  firebase emulators:start --only auth,firestore --project dueline-app
  VITE_EMULATORS=1 npx vite
  python scripts/readme-shots.py

Writes docs/readme/src/assets/{due,pay,calendar,add}.png; the README Kit
(Work/Playbooks/README Kit/render.py) then draws docs/readme/*.webp from them. The data is an invented
household (a landlord, a parking attendant, a phone bill); nothing real.
"""
import datetime as dt
from pathlib import Path
from playwright.sync_api import sync_playwright, expect

BASE = 'http://localhost:5173'
OUT = Path('docs/readme/src/assets')
OUT.mkdir(parents=True, exist_ok=True)
T = dt.date.today()
D = lambda n: (T + dt.timedelta(days=n)).isoformat()
UA = 'Mozilla/5.0 (Linux; Android 16; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0 Mobile Safari/537.36'
FAR = str(4102444800000)  # hide the one-time banners


def add(page, *, kind=None, title, amount, due, upi=None, pay_to=None, variable=False, auto=False, account=None, suggestion=False):
    page.get_by_role('button', name='Add a payment').click()
    s = page.get_by_role('dialog')
    if kind:
        s.get_by_role('group', name='Kind').get_by_role('button', name=kind).click()
    s.locator('#ob-title').fill(title)
    if suggestion:
        s.get_by_role('button', name=f'Use {title}', exact=False).first.click()
    if variable:
        s.get_by_role('button', name='Changes').click()
    s.get_by_label('Amount in rupees').fill(str(amount))
    if auto:
        s.get_by_role('button', name='AutoPay', exact=True).click()
    if upi:
        s.locator('#ob-upi').fill(upi)
        if pay_to:
            s.locator('#ob-payto').fill(pay_to)
    if account:
        s.locator('#ob-account, #ob-acc2').first.fill(account)
    s.locator('#ob-start').fill(due)
    s.get_by_role('button', name='Add payment').click()
    expect(page.get_by_role('dialog')).to_have_count(0, timeout=5000)
    page.wait_for_timeout(250)


with sync_playwright() as p:
    b = p.chromium.launch(channel='chrome')
    ctx = b.new_context(viewport={'width': 393, 'height': 852}, device_scale_factor=2, user_agent=UA, is_mobile=True, has_touch=True)
    page = ctx.new_page()
    page.goto(BASE)
    page.evaluate(f"() => {{ localStorage.setItem('dueline.hide.push', '{FAR}'); localStorage.setItem('dueline.hide.guest', '{FAR}'); }}")
    page.reload()
    page.get_by_role('button', name='Try it without an account').click()
    expect(page.get_by_role('heading', name='What do you pay every month?')).to_be_visible(timeout=10000)

    add(page, kind='Someone I pay', title='Car wash', amount=800, due=D(-2), upi='salim@ybl', pay_to='Salim')
    add(page, kind='Mobile', title='Jio', amount=799, due=D(0), suggestion=True)
    add(page, kind='Subscription', title='Claude', amount=1999, due=D(2), account='HDFC ••4821', suggestion=True)
    add(page, kind='Rent', title='Rent', amount=25000, due=D(4), upi='landlord@sbi', pay_to='Mr Sharma')
    add(page, kind='Someone I pay', title='Parking', amount=1500, due=D(5), upi='rahul@okaxis', pay_to='Rahul')
    add(page, kind='Credit card', title='HDFC Regalia', amount=30000, due=D(9), variable=True, account='HDFC Regalia ••4821')
    add(page, kind='Subscription', title='Netflix', amount=649, due=D(12), suggestion=True)

    page.goto(BASE)
    expect(page.locator('.hero-amount')).to_be_visible(timeout=8000)
    page.wait_for_timeout(1400)
    page.screenshot(path=str(OUT / 'due.png'))

    page.locator('.row', has_text='Parking').get_by_role('button', name='Pay').click()
    page.get_by_role('button', name='QR code').click()
    page.wait_for_timeout(900)
    page.screenshot(path=str(OUT / 'pay.png'))
    page.keyboard.press('Escape')
    page.wait_for_timeout(500)

    page.get_by_role('button', name='Calendar', exact=True).click()
    page.wait_for_timeout(1000)
    page.screenshot(path=str(OUT / 'calendar.png'))

    page.get_by_role('button', name='Due', exact=True).click()
    page.wait_for_timeout(600)
    page.get_by_role('button', name='Add a payment').click()
    s = page.get_by_role('dialog')
    s.get_by_role('group', name='Kind').get_by_role('button', name='Subscription').click()
    s.locator('#ob-title').fill('Spotify')
    page.wait_for_timeout(900)
    page.screenshot(path=str(OUT / 'add.png'))
    ctx.close()

    b.close()
print('written:', sorted(x.name for x in OUT.iterdir()))
