"use client";

type Point={date:string;indicators:Record<string,unknown>};
export function IndicatorTrends({value}:{value:unknown}){
  let points:Point[]=[];
  try{const parsed=typeof value==="string"?JSON.parse(value):value;if(Array.isArray(parsed))points=parsed.map(item=>({date:String(item.date??""),indicators:(item.indicators&&typeof item.indicators==="object"?item.indicators:{}) as Record<string,unknown>}));}catch{return <span>—</span>;}
  const keys=Array.from(new Set(points.flatMap(point=>Object.keys(point.indicators))));
  const charts=keys.map(key=>{const values=points.map(point=>Number(point.indicators[key])).filter(Number.isFinite);if(values.length<2)return null;const min=Math.min(...values),max=Math.max(...values),span=max-min||1;const coords=values.map((v,i)=>`${(i/(values.length-1))*100},${28-((v-min)/span)*24}`).join(" ");return <div className="indicator-trend" key={key} title={`${key}: ${values.join(" → ")}`}><small>{key.replaceAll("_"," ")}</small><svg viewBox="0 0 100 32" role="img" aria-label={`${key} history: ${values.join(", ")}`}><polyline points={coords} fill="none" stroke="#438268" strokeWidth="2" vectorEffect="non-scaling-stroke"/></svg><small>{values[0]} → {values.at(-1)}</small></div>;});
  return charts.some(Boolean)?<><div className="indicator-trends">{charts}</div><style jsx>{`.indicator-trends{display:flex;gap:10px;flex-wrap:wrap;min-width:220px}.indicator-trend{width:100px;color:#52675e}.indicator-trend small{display:block;font-size:10px;text-transform:capitalize}.indicator-trend svg{width:96px;height:30px;display:block;overflow:visible}`}</style></>:<span>Insufficient history</span>;
}
