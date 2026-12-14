# EnergyAudit-System
What we created : an electric company has thousands of household records and wants to know who uses the most electricity, whose usage suddenly went up, and which homes might need an energy audit. My program does that from the console.

What it can do
Show the households with the highest consumption over 12 months
Show the biggest month-to-month increases
List the households that need an audit, most urgent first
Search for a household, add a new one, or record a new monthly reading
Load and save records as CSV files

No data yet? That's fine. It creates 5,000 sample households when there's no households.csv.

How it decides who needs an audit

A household gets on the list if:

it used 600 kWh or more in the latest month, or
its usage jumped by at least 100 kWh and at least 30% in any month of the year.

Homes with more problems go first. These limits are ones I set for the project, not official utility rules.

The data structures, and why we used them
HashMap finds a household by its ID without checking every record.
TreeSet keeps the audit list sorted, even when readings change.
PriorityQueue (as a min-heap) gets the top results without sorting all the households.
HashSet remembers which homes were already audited.
Merge sort arranges all the records for the full report.
Array holds the 12 monthly readings of each household.

One thing to watch out for with TreeSet: a household has to be removed before its readings change, then added back. Otherwise the tree can't find it properly.
