# EnergyAudit-System
What we created : an electric company has thousands of household records and wants to know who uses the most electricity, whose usage suddenly went up, and which homes might need an energy audit. 

What it can do
Show the households with the highest consumption over 12 months
Show the biggest month-to-month increases
List the households that need an audit, most urgent first
Search for a household, add a new one, or record a new monthly reading
Load and save records as CSV files


How it works

1. Load the records. The program reads households.csv. If there is no such file, it creates 5,000 sample households.

2. Analyze each household. It calculates the 12-month total, the largest monthly increase and the number of sudden spikes.

3. Flag homes for audit. A household is flagged if either of these is true:

High usage: 600 kWh or more in the latest month
Spike: a monthly increase of at least 100 kWh that is also at least 30%

4. Put them in order. A home gets one point for high usage, one for having a spike and one more for two or more spikes. More points means more urgent. Ties go to the larger increase, then the ID.


Data structures used
Data structure or algorithm	What it does here
HashMap	Finds a household by its ID
TreeSet	Keeps the audit list in order of urgency
PriorityQueue	Picks the top results without sorting everything
HashSet	Remembers which homes were already audited
Merge sort	Sorts all records when saving them
Array	Holds the 12 monthly readings
Using the program
Option	What happens
1	Shows the highest 12-month totals (you choose how many)
2	Shows the largest monthly increases (you choose how many)
3	Shows how many homes await audit, and the 20 most urgent
4	Audits the next home and removes it from the list
5	Searches for a household by ID
6	Adds a household or records a new monthly reading
7	Saves a sorted report as report.csv
8	Loads another CSV file
0	Saves to households.csv and exits

An audited home can return to the list after it gets a new reading.
