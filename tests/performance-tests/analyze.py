import argparse, csv, sys
from collections import defaultdict
from datetime import datetime


def to_ts(s):
    try:
        return float(s)
    except ValueError:
        return datetime.fromisoformat(s.replace('Z', '+00:00')).timestamp()


def pct(sorted_vals, p):
    if not sorted_vals:
        return float('nan')
    i = min(len(sorted_vals) - 1, max(0, int(round(p / 100 * len(sorted_vals) + 0.5)) - 1))
    return sorted_vals[i]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('csv_file')
    ap.add_argument('--window', type=int, default=30, help='розмір вікна, с')
    ap.add_argument('--p95-limit', type=float, default=200.0, help='поріг p95, мс')
    ap.add_argument('--err-limit', type=float, default=1.0, help='поріг помилок, %%')
    a = ap.parse_args()

    dur = defaultdict(list); fail = defaultdict(list); reqs = defaultdict(int); vus = defaultdict(float)
    t0 = None
    with open(a.csv_file, newline='', encoding='utf-8') as f:
        for row in csv.DictReader(f):
            m = row['metric_name']
            if m not in ('http_req_duration', 'http_req_failed', 'http_reqs', 'vus'):
                continue
            ts = to_ts(row['timestamp'])
            t0 = ts if t0 is None else min(t0, ts)
            val = float(row['metric_value'])
            if m == 'http_req_duration':
                dur[int(ts)].append(val)
            elif m == 'http_req_failed':
                fail[int(ts)].append(val)
            elif m == 'http_reqs':
                reqs[int(ts)] += 1
            elif m == 'vus':
                vus[int(ts)] = max(vus[int(ts)], val)

    if t0 is None:
        sys.exit('У файлі немає потрібних метрик (чи правильний --out csv=...?).')
    t0 = int(t0)

    def win(ts):
        return (ts - t0) // a.window

    wd = defaultdict(list); wf = defaultdict(list); wr = defaultdict(int); wv = defaultdict(float)
    for ts, v in dur.items(): wd[win(ts)].extend(v)
    for ts, v in fail.items(): wf[win(ts)].extend(v)
    for ts, n in reqs.items(): wr[win(ts)] += n
    for ts, v in vus.items(): wv[win(ts)] = max(wv[win(ts)], v)

    rows = []
    print(f"{'t(s)':>6} {'VUs':>5} {'RPS':>7} {'p50ms':>7} {'p95ms':>7} {'p99ms':>7} {'err%':>6}  flag")
    for w in sorted(wd):
        d = sorted(wd[w]); fl = wf.get(w, [])
        err = 100.0 * sum(fl) / len(fl) if fl else 0.0
        p50, p95, p99 = pct(d, 50), pct(d, 95), pct(d, 99)
        rps = wr.get(w, len(d)) / a.window
        flag = ''
        if err > a.err_limit: flag = 'ERRORS'
        elif p95 > a.p95_limit: flag = 'SLOW'
        rows.append((w * a.window, int(wv[w]), round(rps, 1), round(p50, 1), round(p95, 1), round(p99, 1), round(err, 2), flag))
        print(f"{w * a.window:>6} {int(wv[w]):>5} {rps:>7.1f} {p50:>7.1f} {p95:>7.1f} {p99:>7.1f} {err:>6.2f}  {flag}")

    out = a.csv_file.rsplit('.', 1)[0] + '.windows.csv'
    with open(out, 'w', newline='', encoding='utf-8') as f:
        wr_ = csv.writer(f)
        wr_.writerow(['t_sec', 'vus', 'rps', 'p50_ms', 'p95_ms', 'p99_ms', 'err_pct', 'flag'])
        wr_.writerows(rows)

    slow = [r for r in rows if r[7]]
    if slow:
        first = slow[0]
        print(f"\nПерше вікно з порушенням порога: t={first[0]}s, VUs≈{first[1]}, p95={first[4]} ms, err={first[6]}%  <- початок деградації")
        err_rows = [r for r in rows if r[6] > 10]
        if err_rows:
            print(f"Помилок > 10%: з t={err_rows[0][0]}s, VUs≈{err_rows[0][1]}  <- орієнтовна точка відмови")
    else:
        print('\nЖодне вікно не порушило порогів.')
    print(f'Таблицю збережено: {out}')


if __name__ == '__main__':
    main()
