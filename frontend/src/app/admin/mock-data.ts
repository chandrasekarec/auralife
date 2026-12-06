export type Client = {
  id: string;
  name: string;
  age: number;
  gender: string;
  phone: string;
  email: string;
  package: string;
  registered: string;
  sessions: string;
  status: "Active" | "New" | "Completed" | "On hold";
  conditions: string[];
};

export type Registration = {
  id: string;
  name: string;
  age: number;
  package: string;
  submitted: string;
  status: "Pending" | "Approved" | "Rejected";
};

export type Appointment = {
  id: string;
  name: string;
  date: string;
  time: string;
  timezone: string;
  package: string;
  status: "Confirmed" | "Pending" | "Cancelled";
};

export const initialClients: Client[] = [
  { id: "AL-48219", name: "Meera Subramanian", age: 58, gender: "Female", phone: "+91 98400 11223", email: "meera.s@example.test", package: "Arthritis / Knee Pain", registered: "2026-12-05", sessions: "3 / 7", status: "Active", conditions: ["Knee pain", "Leg swelling", "Hypertension"] },
  { id: "AL-48218", name: "Rajesh Kumar", age: 49, gender: "Male", phone: "+91 98400 22134", email: "rajesh.k@example.test", package: "Diabetes Support", registered: "2026-12-04", sessions: "1 / 7", status: "New", conditions: ["Diabetes", "Fatigue"] },
  { id: "AL-48212", name: "Lakshmi Narayanan", age: 67, gender: "Female", phone: "+91 98400 33145", email: "lakshmi.n@example.test", package: "Parental Care – Couple", registered: "2026-12-02", sessions: "5 / 7", status: "Active", conditions: ["Joint pain", "Insomnia"] },
  { id: "AL-48197", name: "Arun Prakash", age: 36, gender: "Male", phone: "+91 98400 44156", email: "arun.p@example.test", package: "Cardiac / Bypass Support", registered: "2026-11-29", sessions: "7 / 7", status: "Completed", conditions: ["Cardiac support", "Stress"] },
  { id: "AL-48185", name: "Nithya Rajan", age: 31, gender: "Female", phone: "+91 98400 55167", email: "nithya.r@example.test", package: "ADHD Support", registered: "2026-11-26", sessions: "2 / 7", status: "Active", conditions: ["Focus support", "Anxiety"] },
  { id: "AL-48169", name: "Suresh Babu", age: 54, gender: "Male", phone: "+91 98400 66178", email: "suresh.b@example.test", package: "Financial Healing", registered: "2026-11-21", sessions: "4 / 7", status: "On hold", conditions: ["Financial stress"] },
  { id: "AL-48148", name: "Kavitha Mohan", age: 43, gender: "Female", phone: "+91 98400 77189", email: "kavitha.m@example.test", package: "Addiction Recovery", registered: "2026-11-16", sessions: "6 / 7", status: "Active", conditions: ["Recovery support", "Insomnia"] },
];

export const initialRegistrations: Registration[] = [
  { id: "REG-2301", name: "Anand Krishnan", age: 52, package: "Diabetes Support", submitted: "Today, 9:42 AM", status: "Pending" },
  { id: "REG-2300", name: "Priya Srinivasan", age: 39, package: "Parental Care – Single", submitted: "Today, 8:16 AM", status: "Pending" },
  { id: "REG-2298", name: "Karthik Raman", age: 46, package: "Cardiac / Bypass Support", submitted: "Yesterday, 6:20 PM", status: "Pending" },
  { id: "REG-2294", name: "Divya Venkatesh", age: 28, package: "ADHD Support", submitted: "Yesterday, 2:15 PM", status: "Approved" },
];

export const initialAppointments: Appointment[] = [
  { id: "APT-101", name: "Meera Subramanian", date: "2026-12-06", time: "10:00 AM", timezone: "Asia/Kolkata (IST)", package: "Arthritis / Knee Pain", status: "Confirmed" },
  { id: "APT-102", name: "Rajesh Kumar", date: "2026-12-06", time: "2:30 PM", timezone: "Asia/Kolkata (IST)", package: "Diabetes Support", status: "Pending" },
  { id: "APT-103", name: "Lakshmi Narayanan", date: "2026-12-07", time: "8:00 AM", timezone: "Europe/London (GMT)", package: "Parental Care – Couple", status: "Confirmed" },
  { id: "APT-104", name: "Nithya Rajan", date: "2026-12-08", time: "5:00 PM", timezone: "Asia/Kolkata (IST)", package: "ADHD Support", status: "Pending" },
];

export const packages = [
  { name: "Diabetes Support", description: "Complementary energy support alongside medical care.", price: 7000, sessions: 7, duration: "4 weeks", active: true },
  { name: "Cardiac / Bypass Support", description: "Wellness support for clients seeking cardiac recovery support.", price: 9000, sessions: 7, duration: "5 weeks", active: true },
  { name: "Arthritis / Knee Pain", description: "Complementary support for joint comfort and mobility.", price: 6500, sessions: 7, duration: "4 weeks", active: true },
  { name: "Parental Care – Single", description: "Distance healing support plan for one parent.", price: 6000, sessions: 7, duration: "4 weeks", active: true },
  { name: "Parental Care – Couple", description: "Distance healing support plan for both parents.", price: 10000, sessions: 7, duration: "4 weeks", active: true },
  { name: "Financial Healing", description: "Energy-based wellness support for personal goals.", price: 7500, sessions: 7, duration: "5 weeks", active: true },
  { name: "ADHD Support", description: "Complementary focus and wellbeing support.", price: 7000, sessions: 7, duration: "4 weeks", active: true },
  { name: "Addiction Recovery", description: "Confidential complementary recovery support.", price: 8500, sessions: 7, duration: "5 weeks", active: false },
  { name: "Free Sample Healing", description: "One introductory sample session for first-time clients.", price: 0, sessions: 1, duration: "1 session", active: true },
];

export const initialPrograms = [
  { id: "PR-01", name: "Diabetes Management", description: "Complementary energy support alongside medical care.", focus: "Metabolic wellbeing", sessions: 7, duration: "4 weeks", active: true },
  { id: "PR-02", name: "Cardiac & Heart Support", description: "Complementary wellbeing support alongside professional care.", focus: "Heart wellbeing", sessions: 7, duration: "5 weeks", active: true },
  { id: "PR-03", name: "Arthritis & Joint Relief", description: "Complementary support for joint comfort and personal wellbeing.", focus: "Joint wellbeing", sessions: 7, duration: "4 weeks", active: true },
  { id: "PR-04", name: "Parental Care from Afar", description: "A distance-support option for one or both parents.", focus: "Distance care", sessions: 7, duration: "4 weeks", active: true },
  { id: "PR-05", name: "Financial & Career Prosperity", description: "Wellness support for personal work and financial goals.", focus: "Personal goals", sessions: 7, duration: "5 weeks", active: true },
  { id: "PR-06", name: "ADHD & Addiction Recovery", description: "Complementary wellbeing support for focus and recovery journeys.", focus: "Focus & recovery", sessions: 7, duration: "4 weeks", active: false },
];

export type Payment = {
  id: string;
  client: string;
  package: string;
  amount: number;
  date: string;
  method: string;
  status: "Paid" | "Pending" | "Refunded";
};

export const initialPayments: Payment[] = [
  { id: "PAY-301", client: "Meera Subramanian", package: "Arthritis / Knee Pain", amount: 6500, date: "2026-12-05", method: "Manual entry", status: "Paid" },
  { id: "PAY-300", client: "Rajesh Kumar", package: "Diabetes Support", amount: 7000, date: "2026-12-06", method: "Offline", status: "Pending" },
  { id: "PAY-299", client: "Lakshmi Narayanan", package: "Parental Care – Couple", amount: 10000, date: "2026-12-04", method: "Manual entry", status: "Paid" },
  { id: "PAY-298", client: "Arun Prakash", package: "Cardiac / Bypass Support", amount: 9000, date: "2026-12-03", method: "Offline", status: "Refunded" },
];

export const initialAdminUsers = [
  { id: "USR-01", name: "Ananya Raman", email: "ananya.r@example.test", role: "Administrator", status: "Active" },
  { id: "USR-02", name: "Vikram Suresh", email: "vikram.s@example.test", role: "Therapist", status: "Active" },
  { id: "USR-03", name: "Maya Krishnan", email: "maya.k@example.test", role: "Coordinator", status: "Inactive" },
];

export const initialNotifications = [
  { id: "NT-1", category: "New Registration", title: "Anand Krishnan submitted a registration", time: "9:42 AM", read: false },
  { id: "NT-2", category: "New Booking", title: "Rajesh Kumar requested an appointment", time: "8:16 AM", read: false },
  { id: "NT-3", category: "Feedback Received", title: "Meera shared a session 3 check-in", time: "Yesterday", read: true },
  { id: "NT-4", category: "Follow-up Pending", title: "Session 2 check-in is due today", time: "Yesterday", read: false },
  { id: "NT-5", category: "Report Generated", title: "A sample progress report is ready", time: "Dec 4", read: true },
];

export const initialFeedback = [
  { id: "FB-701", client: "Meera Subramanian", package: "Arthritis / Knee Pain", session: 3, date: "Dec 6, 2026", rating: 5, comment: "I felt relaxed after the session and my sleep has been better.", status: "Pending", followUp: "24-hour check-in received" },
  { id: "FB-699", client: "Arun Prakash", package: "Cardiac Support", session: 7, date: "Dec 5, 2026", rating: 4, comment: "A supportive experience throughout the program.", status: "Approved", followUp: "Final review complete" },
  { id: "FB-695", client: "Nithya Rajan", package: "ADHD Support", session: 2, date: "Dec 4, 2026", rating: 5, comment: "The sessions have helped me keep a calmer routine.", status: "Pending", followUp: "24-hour check-in pending" },
];

export const initialTestimonials = [
  { id: "TM-101", age: 58, package: "Arthritis / Knee Pain", category: "Joint wellbeing", comment: "I could move more comfortably after several sessions and felt hopeful throughout the process.", approved: true, published: true },
  { id: "TM-102", age: 42, package: "Stress & sleep", category: "Emotional wellbeing", comment: "The sessions gave me a quiet sense of balance. My sleep improved gradually.", approved: true, published: false },
  { id: "TM-103", age: 67, package: "Parental Care", category: "Distance care", comment: "My parents felt cared for and we received thoughtful updates after each session.", approved: false, published: false },
];

export const initialTherapists = [
  { id: "TH-01", name: "Dr. Ananya Raman", email: "ananya.r@example.test", phone: "+91 98800 12345", role: "Lead Therapist", assigned: 18, active: true },
  { id: "TH-02", name: "Vikram Suresh", email: "vikram.s@example.test", phone: "+91 98800 23456", role: "Energy Therapist", assigned: 12, active: true },
  { id: "TH-03", name: "Maya Krishnan", email: "maya.k@example.test", phone: "+91 98800 34567", role: "Client Coordinator", assigned: 0, active: false },
];

export const appointmentChart = [
  { label: "Mon", booked: 8, done: 6 }, { label: "Tue", booked: 11, done: 8 },
  { label: "Wed", booked: 9, done: 7 }, { label: "Thu", booked: 13, done: 10 },
  { label: "Fri", booked: 10, done: 8 }, { label: "Sat", booked: 15, done: 12 },
  { label: "Sun", booked: 6, done: 4 },
];

export const registrationChart = [
  { label: "Jul", value: 18 }, { label: "Aug", value: 24 }, { label: "Sep", value: 21 },
  { label: "Oct", value: 32 }, { label: "Nov", value: 38 }, { label: "Dec", value: 29 },
];

export const assessmentLocations = [
  "Basic", "Sex", "Meng Mein", "Navel", "Spleen", "Solar Plexus Front", "Solar Plexus Back",
  "Heart Front", "Heart Back", "Throat", "Ajna", "Forehead", "Crown",
];

export const chakraStates = ["Congestion", "Depletion", "Over-Activation", "Under-Activation", "Balanced / Normal"];
