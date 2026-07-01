"""
Generates a sample products CSV to test the bulk-upload pipeline.
Usage:
    python generate_sample_csv.py 1000000 sample_1m.csv
"""
import csv
import random
import sys
import datetime

def main():
    rows = int(sys.argv[1]) if len(sys.argv) > 1 else 10000
    outfile = sys.argv[2] if len(sys.argv) > 2 else "sample.csv"

    eans = [f"{random.randint(1000000000000, 9999999999999)}" for _ in range(max(1, rows // 20))]

    with open(outfile, "w", newline="") as f:
        writer = csv.writer(f)
        writer.writerow(["WID", "EAN", "Manufacturing_Date", "Expiry_Date"])
        base = datetime.date(2024, 1, 1)
        for i in range(rows):
            wid = f"WID{i:09d}"
            ean = random.choice(eans)
            mfg = base + datetime.timedelta(days=random.randint(0, 500))
            exp = mfg + datetime.timedelta(days=random.randint(90, 730))
            writer.writerow([wid, ean, mfg.isoformat(), exp.isoformat()])

    print(f"Wrote {rows} rows to {outfile}")

if __name__ == "__main__":
    main()
