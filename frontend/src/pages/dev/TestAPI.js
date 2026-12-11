import React, { useState } from "react";
import TokenStatus from "./TokenStatus";

const TestAPI = () => {
    const API_URL = process.env.REACT_APP_API_URL || "http://localhost:3001";

    // Request State
    const [method, setMethod] = useState("GET");
    const [endpoint, setEndpoint] = useState("/api/data");
    const [activeTab, setActiveTab] = useState("params"); // 'params' | 'headers' | 'body'
    
    // Key-Value pairs for Params & Headers
    const [queryParams, setQueryParams] = useState([
        { key: "query", value: "", enabled: true },
        { key: "sort", value: "DESC", enabled: false },
        { key: "limit", value: "10", enabled: false }
    ]);
    
    const [headers, setHeaders] = useState([
        { key: "Content-Type", value: "application/json", enabled: true }
    ]);
    
    const [requestBody, setRequestBody] = useState('{\n  "name": "Test Item",\n  "status": "active"\n}');

    // Response State
    const [response, setResponse] = useState(null);
    const [responseHeaders, setResponseHeaders] = useState(null);
    const [responseStatus, setResponseStatus] = useState(null);
    const [responseTime, setResponseTime] = useState(null);
    const [responseSize, setResponseSize] = useState(null);
    const [loading, setLoading] = useState(false);
    const [responseActiveTab, setResponseActiveTab] = useState("body"); // 'body' | 'headers'
    const [copied, setCopied] = useState(false);

    // History State
    const [history, setHistory] = useState([]);
    const [showHistory, setShowHistory] = useState(true);

    // Helper functions for Key-Value lists
    const handleParamChange = (index, field, value) => {
        const updated = [...queryParams];
        updated[index][field] = value;
        setQueryParams(updated);
    };

    const addParamRow = () => {
        setQueryParams([...queryParams, { key: "", value: "", enabled: true }]);
    };

    const removeParamRow = (index) => {
        setQueryParams(queryParams.filter((_, i) => i !== index));
    };

    const handleHeaderChange = (index, field, value) => {
        const updated = [...headers];
        updated[index][field] = value;
        setHeaders(updated);
    };

    const addHeaderRow = () => {
        setHeaders([...headers, { key: "", value: "", enabled: true }]);
    };

    const removeHeaderRow = (index) => {
        setHeaders(headers.filter((_, i) => i !== index));
    };

    // Format JSON body helper
    const handleFormatJson = () => {
        try {
            const parsed = JSON.parse(requestBody);
            setRequestBody(JSON.stringify(parsed, null, 2));
        } catch (e) {
            alert("JSON không hợp lệ! Vui lòng kiểm tra lại cấu trúc JSON.");
        }
    };

    // Build final URL with Query Parameters
    const buildFullUrl = () => {
        let baseUrl = endpoint.trim();
        if (!baseUrl.startsWith("http://") && !baseUrl.startsWith("https://")) {
            baseUrl = `${API_URL}${baseUrl.startsWith("/") ? "" : "/"}${baseUrl}`;
        }

        const enabledParams = queryParams.filter(p => p.enabled && p.key.trim() !== "");
        if (enabledParams.length > 0) {
            const queryString = enabledParams
                .map(p => `${encodeURIComponent(p.key.trim())}=${encodeURIComponent(p.value.trim())}`)
                .join("&");
            baseUrl += (baseUrl.includes("?") ? "&" : "?") + queryString;
        }

        return baseUrl;
    };

    // Send Request Handler
    const handleSendRequest = async () => {
        setLoading(true);
        setResponse(null);
        setResponseStatus(null);
        setResponseHeaders(null);
        setResponseTime(null);
        setResponseSize(null);

        const targetUrl = buildFullUrl();
        const startTime = performance.now();

        // Build Custom Headers Object
        const customHeaders = {};
        headers.filter(h => h.enabled && h.key.trim() !== "").forEach(h => {
            customHeaders[h.key.trim()] = h.value.trim();
        });

        const fetchOptions = {
            method: method,
            headers: customHeaders,
            credentials: "include"
        };

        if (["POST", "PUT", "PATCH"].includes(method) && requestBody.trim()) {
            fetchOptions.body = requestBody;
        }

        try {
            const res = await fetch(targetUrl, fetchOptions);
            const endTime = performance.now();
            const duration = Math.round(endTime - startTime);
            setResponseTime(duration);

            // Extract Response Status
            setResponseStatus({
                code: res.status,
                text: res.statusText || (res.ok ? "OK" : "Error"),
                ok: res.ok
            });

            // Extract Response Headers
            const resHeadersObj = {};
            res.headers.forEach((val, key) => {
                resHeadersObj[key] = val;
            });
            setResponseHeaders(resHeadersObj);

            // Extract Data
            const contentType = res.headers.get("content-type");
            let data;
            if (contentType && contentType.includes("application/json")) {
                data = await res.json();
            } else {
                data = await res.text();
            }

            setResponse(data);
            const dataString = typeof data === "object" ? JSON.stringify(data) : data;
            setResponseSize((new Blob([dataString]).size / 1024).toFixed(2));

            // Add to History
            const historyItem = {
                id: Date.now(),
                method,
                url: targetUrl,
                status: res.status,
                statusOk: res.ok,
                time: duration,
                timestamp: new Date().toLocaleTimeString(),
                savedState: { method, endpoint, queryParams, headers, requestBody }
            };
            setHistory(prev => [historyItem, ...prev.slice(0, 19)]); // Keep last 20 items

        } catch (err) {
            const endTime = performance.now();
            setResponseTime(Math.round(endTime - startTime));
            setResponseStatus({ code: 0, text: "Network Error / Server Unreachable", ok: false });
            setResponse({ error: err.message || "Failed to fetch" });
        } finally {
            setLoading(false);
        }
    };

    // Restore request from history
    const loadFromHistory = (item) => {
        if (!item.savedState) return;
        setMethod(item.savedState.method);
        setEndpoint(item.savedState.endpoint);
        setQueryParams(item.savedState.queryParams || []);
        setHeaders(item.savedState.headers || []);
        setRequestBody(item.savedState.requestBody || "");
    };

    // Copy Response JSON to Clipboard
    const copyToClipboard = () => {
        if (!response) return;
        const textToCopy = typeof response === "object" ? JSON.stringify(response, null, 2) : response;
        navigator.clipboard.writeText(textToCopy);
        setCopied(true);
        setTimeout(() => setCopied(false), 2000);
    };

    // Method Color Badge Helpers
    const getMethodColor = (m) => {
        switch (m) {
            case "GET": return "bg-green-600 text-white font-bold";
            case "POST": return "bg-blue-600 text-white font-bold";
            case "PUT": return "bg-yellow-600 text-white font-bold";
            case "DELETE": return "bg-red-600 text-white font-bold";
            case "PATCH": return "bg-purple-600 text-white font-bold";
            default: return "bg-gray-600 text-white font-bold";
        }
    };

    const getStatusBadge = (status) => {
        if (!status) return null;
        let colorClass = "bg-gray-700 text-gray-200";
        if (status.code >= 200 && status.code < 300) colorClass = "bg-green-600/30 text-green-400 border border-green-500/50";
        else if (status.code >= 400 && status.code < 500) colorClass = "bg-yellow-600/30 text-yellow-400 border border-yellow-500/50";
        else if (status.code >= 500 || status.code === 0) colorClass = "bg-red-600/30 text-red-400 border border-red-500/50";

        return (
            <span className={`px-2.5 py-1 rounded text-xs font-semibold ${colorClass}`}>
                {status.code > 0 ? `${status.code} ${status.text}` : status.text}
            </span>
        );
    };

    return (
        <div className="w-full min-h-screen bg-[#121824] text-gray-100 p-4 md:p-6 font-sans">
            <TokenStatus />
            {/* Header Banner */}
            <div className="flex items-center justify-between pb-4 mb-6 border-b border-gray-800">
                <div className="flex items-center gap-3">
                    <div className="p-2 bg-indigo-600/20 text-indigo-400 rounded-lg border border-indigo-500/30">
                        <svg className="w-6 h-6" fill="none" stroke="currentColor" viewBox="0 0 24 24">
                            <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M8 9l3 3-3 3m5 0h3M5 20h14a2 2 0 002-2V6a2 2 0 002-2H5a2 2 0 00-2 2v12a2 2 0 002 2z" />
                        </svg>
                    </div>
                    <div>
                        <h1 className="text-xl font-bold tracking-tight text-white">API Tester Console</h1>
                        <p className="text-xs text-gray-400">Công cụ kiểm thử endpoint API dành cho Server & Developer Maintenance</p>
                    </div>
                </div>

                <div className="flex items-center gap-2">
                    <button 
                        onClick={() => setShowHistory(!showHistory)}
                        className={`px-3 py-1.5 text-xs font-medium rounded-lg border transition ${
                            showHistory 
                                ? "bg-indigo-600/20 text-indigo-300 border-indigo-500/40" 
                                : "bg-gray-800 text-gray-400 border-gray-700 hover:bg-gray-700"
                        }`}
                    >
                        {showHistory ? "Ẩn Lịch sử" : "Hiện Lịch sử"} ({history.length})
                    </button>
                </div>
            </div>

            {/* Main Content Layout */}
            <div className="grid grid-cols-1 lg:grid-cols-12 gap-6">
                
                {/* Left/Main Column: URL Input & Request Builder */}
                <div className={`${showHistory ? "lg:col-span-8" : "lg:col-span-12"} space-y-6`}>
                    
                    {/* URL Bar & Method Selector */}
                    <div className="bg-[#1a2234] border border-gray-800 rounded-xl p-3 shadow-lg">
                        <div className="flex flex-col sm:flex-row gap-2">
                            {/* Method Selector */}
                            <select
                                value={method}
                                onChange={(e) => setMethod(e.target.value)}
                                className={`px-3 py-2.5 rounded-lg text-sm outline-none cursor-pointer border border-transparent transition ${getMethodColor(method)}`}
                            >
                                <option value="GET" className="bg-[#1a2234] text-green-400 font-bold">GET</option>
                                <option value="POST" className="bg-[#1a2234] text-blue-400 font-bold">POST</option>
                                <option value="PUT" className="bg-[#1a2234] text-yellow-400 font-bold">PUT</option>
                                <option value="DELETE" className="bg-[#1a2234] text-red-400 font-bold">DELETE</option>
                                <option value="PATCH" className="bg-[#1a2234] text-purple-400 font-bold">PATCH</option>
                            </select>

                            {/* Endpoint Input */}
                            <div className="relative flex-1">
                                <input
                                    type="text"
                                    value={endpoint}
                                    onChange={(e) => setEndpoint(e.target.value)}
                                    placeholder="/api/endpoint hoặc http://localhost:3001/api/..."
                                    className="w-full bg-[#121824] border border-gray-700 rounded-lg px-3 py-2.5 text-sm text-gray-100 placeholder-gray-500 focus:outline-none focus:border-indigo-500 transition"
                                />
                                <span className="absolute right-3 top-2.5 text-[10px] text-gray-500 font-mono hidden sm:inline">
                                    Base: {API_URL}
                                </span>
                            </div>

                            {/* Send Button */}
                            <button
                                onClick={handleSendRequest}
                                disabled={loading}
                                className={`px-6 py-2.5 rounded-lg text-sm font-semibold text-white flex items-center justify-center gap-2 transition ${
                                    loading 
                                        ? "bg-indigo-700 cursor-not-allowed opacity-75" 
                                        : "bg-indigo-600 hover:bg-indigo-500 active:scale-95 shadow-md shadow-indigo-600/30"
                                }`}
                            >
                                {loading ? (
                                    <>
                                        <svg className="animate-spin h-4 w-4 text-white" fill="none" viewBox="0 0 24 24">
                                            <circle className="opacity-25" cx="12" cy="12" r="10" stroke="currentColor" strokeWidth="4"></circle>
                                            <path className="opacity-75" fill="currentColor" d="M4 12a8 8 0 018-8V0C5.373 0 0 5.373 0 12h4zm2 5.291A7.962 7.962 0 014 12H0c0 3.042 1.135 5.824 3 7.938l3-2.647z"></path>
                                        </svg>
                                        <span>Đang gửi...</span>
                                    </>
                                ) : (
                                    <>
                                        <span>Send</span>
                                        <svg className="w-4 h-4" fill="none" stroke="currentColor" viewBox="0 0 24 24">
                                            <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M14 5l7 7m0 0l-7 7m7-7H3" />
                                        </svg>
                                    </>
                                )}
                            </button>
                        </div>

                        {/* Full Compiled URL Preview */}
                        <div className="mt-2.5 px-2 text-[11px] text-gray-400 font-mono overflow-x-auto whitespace-nowrap flex items-center gap-1">
                            <span className="text-gray-500">Full Request:</span>
                            <span className="text-indigo-300">{buildFullUrl()}</span>
                        </div>
                    </div>

                    {/* Request Tabs Section (Params, Headers, Body) */}
                    <div className="bg-[#1a2234] border border-gray-800 rounded-xl overflow-hidden shadow-lg">
                        <div className="flex border-b border-gray-800 bg-[#151c2a]">
                            <button
                                onClick={() => setActiveTab("params")}
                                className={`px-4 py-3 text-xs font-semibold flex items-center gap-2 border-b-2 transition ${
                                    activeTab === "params"
                                        ? "border-indigo-500 text-indigo-400 bg-[#1a2234]"
                                        : "border-transparent text-gray-400 hover:text-gray-200"
                                }`}
                            >
                                <span>Params</span>
                                <span className="bg-gray-800 text-gray-400 px-1.5 py-0.5 rounded text-[10px]">
                                    {queryParams.filter(p => p.enabled && p.key).length}
                                </span>
                            </button>

                            <button
                                onClick={() => setActiveTab("headers")}
                                className={`px-4 py-3 text-xs font-semibold flex items-center gap-2 border-b-2 transition ${
                                    activeTab === "headers"
                                        ? "border-indigo-500 text-indigo-400 bg-[#1a2234]"
                                        : "border-transparent text-gray-400 hover:text-gray-200"
                                }`}
                            >
                                <span>Headers</span>
                                <span className="bg-gray-800 text-gray-400 px-1.5 py-0.5 rounded text-[10px]">
                                    {headers.filter(h => h.enabled && h.key).length}
                                </span>
                            </button>

                            {["POST", "PUT", "PATCH"].includes(method) && (
                                <button
                                    onClick={() => setActiveTab("body")}
                                    className={`px-4 py-3 text-xs font-semibold flex items-center gap-2 border-b-2 transition ${
                                        activeTab === "body"
                                            ? "border-indigo-500 text-indigo-400 bg-[#1a2234]"
                                            : "border-transparent text-gray-400 hover:text-gray-200"
                                    }`}
                                >
                                    <span>Body (JSON)</span>
                                </button>
                            )}
                        </div>

                        {/* Tab Content Panels */}
                        <div className="p-4">
                            {/* PARAMS TAB */}
                            {activeTab === "params" && (
                                <div className="space-y-3">
                                    <div className="flex items-center justify-between text-xs text-gray-400 mb-2">
                                        <span>Query Parameters (Tham số URL)</span>
                                        <button
                                            onClick={addParamRow}
                                            className="text-indigo-400 hover:text-indigo-300 font-medium flex items-center gap-1"
                                        >
                                            + Thêm Param
                                        </button>
                                    </div>
                                    
                                    {queryParams.map((param, index) => (
                                        <div key={index} className="flex items-center gap-2">
                                            <input
                                                type="checkbox"
                                                checked={param.enabled}
                                                onChange={(e) => handleParamChange(index, "enabled", e.target.checked)}
                                                className="w-4 h-4 rounded bg-gray-900 border-gray-700 text-indigo-600 focus:ring-0 cursor-pointer"
                                            />
                                            <input
                                                type="text"
                                                placeholder="Key (e.g. query)"
                                                value={param.key}
                                                onChange={(e) => handleParamChange(index, "key", e.target.value)}
                                                className="w-1/2 bg-[#121824] border border-gray-700 rounded px-3 py-1.5 text-xs text-white focus:outline-none focus:border-indigo-500"
                                            />
                                            <input
                                                type="text"
                                                placeholder="Value (e.g. search_term)"
                                                value={param.value}
                                                onChange={(e) => handleParamChange(index, "value", e.target.value)}
                                                className="w-1/2 bg-[#121824] border border-gray-700 rounded px-3 py-1.5 text-xs text-white focus:outline-none focus:border-indigo-500"
                                            />
                                            <button
                                                onClick={() => removeParamRow(index)}
                                                className="p-1.5 text-gray-500 hover:text-red-400 transition"
                                                title="Xóa dòng"
                                            >
                                                ✕
                                            </button>
                                        </div>
                                    ))}
                                </div>
                            )}

                            {/* HEADERS TAB */}
                            {activeTab === "headers" && (
                                <div className="space-y-3">
                                    <div className="flex items-center justify-between text-xs text-gray-400 mb-2">
                                        <span>Request Headers</span>
                                        <button
                                            onClick={addHeaderRow}
                                            className="text-indigo-400 hover:text-indigo-300 font-medium flex items-center gap-1"
                                        >
                                            + Thêm Header
                                        </button>
                                    </div>

                                    {headers.map((header, index) => (
                                        <div key={index} className="flex items-center gap-2">
                                            <input
                                                type="checkbox"
                                                checked={header.enabled}
                                                onChange={(e) => handleHeaderChange(index, "enabled", e.target.checked)}
                                                className="w-4 h-4 rounded bg-gray-900 border-gray-700 text-indigo-600 focus:ring-0 cursor-pointer"
                                            />
                                            <input
                                                type="text"
                                                placeholder="Header Name (e.g. Authorization)"
                                                value={header.key}
                                                onChange={(e) => handleHeaderChange(index, "key", e.target.value)}
                                                className="w-1/2 bg-[#121824] border border-gray-700 rounded px-3 py-1.5 text-xs text-white focus:outline-none focus:border-indigo-500"
                                            />
                                            <input
                                                type="text"
                                                placeholder="Header Value (e.g. Bearer token)"
                                                value={header.value}
                                                onChange={(e) => handleHeaderChange(index, "value", e.target.value)}
                                                className="w-1/2 bg-[#121824] border border-gray-700 rounded px-3 py-1.5 text-xs text-white focus:outline-none focus:border-indigo-500"
                                            />
                                            <button
                                                onClick={() => removeHeaderRow(index)}
                                                className="p-1.5 text-gray-500 hover:text-red-400 transition"
                                                title="Xóa dòng"
                                            >
                                                ✕
                                            </button>
                                        </div>
                                    ))}
                                </div>
                            )}

                            {/* BODY TAB */}
                            {["POST", "PUT", "PATCH"].includes(method) && activeTab === "body" && (
                                <div className="space-y-2">
                                    <div className="flex items-center justify-between text-xs text-gray-400 mb-1">
                                        <span>Raw Payload (JSON Format)</span>
                                        <button
                                            onClick={handleFormatJson}
                                            className="px-2.5 py-1 bg-gray-800 hover:bg-gray-700 text-indigo-300 rounded text-xs transition"
                                        >
                                            Format / Beautify JSON
                                        </button>
                                    </div>
                                    <textarea
                                        rows={8}
                                        value={requestBody}
                                        onChange={(e) => setRequestBody(e.target.value)}
                                        placeholder='{\n  "key": "value"\n}'
                                        className="w-full bg-[#121824] border border-gray-700 rounded-lg p-3 text-xs font-mono text-green-300 focus:outline-none focus:border-indigo-500 leading-relaxed"
                                    ></textarea>
                                </div>
                            )}
                        </div>
                    </div>

                    {/* RESPONSE PANEL SECTION */}
                    <div className="bg-[#1a2234] border border-gray-800 rounded-xl overflow-hidden shadow-lg">
                        {/* Response Top Toolbar */}
                        <div className="flex flex-wrap items-center justify-between border-b border-gray-800 bg-[#151c2a] px-4 py-3">
                            <div className="flex items-center gap-3">
                                <span className="text-xs font-bold text-gray-300">RESPONSE</span>
                                {getStatusBadge(responseStatus)}
                                {responseTime !== null && (
                                    <span className="text-xs text-gray-400 font-mono">
                                        ⏱️ {responseTime} ms
                                    </span>
                                )}
                                {responseSize !== null && (
                                    <span className="text-xs text-gray-400 font-mono">
                                        📦 {responseSize} KB
                                    </span>
                                )}
                            </div>

                            {response && (
                                <div className="flex items-center gap-2 mt-2 sm:mt-0">
                                    <div className="flex rounded-lg bg-[#121824] p-0.5 border border-gray-800">
                                        <button
                                            onClick={() => setResponseActiveTab("body")}
                                            className={`px-3 py-1 text-[11px] rounded font-medium transition ${
                                                responseActiveTab === "body" ? "bg-indigo-600 text-white" : "text-gray-400 hover:text-gray-200"
                                            }`}
                                        >
                                            Body
                                        </button>
                                        <button
                                            onClick={() => setResponseActiveTab("headers")}
                                            className={`px-3 py-1 text-[11px] rounded font-medium transition ${
                                                responseActiveTab === "headers" ? "bg-indigo-600 text-white" : "text-gray-400 hover:text-gray-200"
                                            }`}
                                        >
                                            Headers
                                        </button>
                                    </div>

                                    <button
                                        onClick={copyToClipboard}
                                        className="px-3 py-1 text-xs bg-gray-800 hover:bg-gray-700 text-gray-200 rounded flex items-center gap-1 transition"
                                    >
                                        {copied ? "✓ Da Copy!" : "📋 Copy"}
                                    </button>
                                </div>
                            )}
                        </div>

                        {/* Response Content Body */}
                        <div className="p-4 min-h-[220px]">
                            {loading ? (
                                <div className="flex flex-col items-center justify-center py-12 text-gray-400">
                                    <div className="animate-spin rounded-full h-8 w-8 border-b-2 border-indigo-500 mb-3"></div>
                                    <p className="text-xs">Đang chờ phản hồi từ Server...</p>
                                </div>
                            ) : !responseStatus ? (
                                <div className="flex flex-col items-center justify-center py-12 text-gray-500">
                                    <svg className="w-10 h-10 mb-2 opacity-50" fill="none" stroke="currentColor" viewBox="0 0 24 24">
                                        <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="1.5" d="M13 10V3L4 14h7v7l9-11h-7z" />
                                    </svg>
                                    <p className="text-xs">Nhấn "Send" để bắt đầu kiểm thử request</p>
                                </div>
                            ) : responseActiveTab === "headers" && responseHeaders ? (
                                <div className="bg-[#121824] p-3 rounded-lg border border-gray-800 font-mono text-xs text-gray-300 space-y-1.5 max-h-[400px] overflow-y-auto">
                                    {Object.entries(responseHeaders).map(([key, val]) => (
                                        <div key={key} className="flex">
                                            <span className="text-indigo-400 w-1/3 font-semibold">{key}:</span>
                                            <span className="text-gray-300 w-2/3 break-all">{val}</span>
                                        </div>
                                    ))}
                                </div>
                            ) : (
                                <div className="relative">
                                    <pre className="bg-[#121824] p-4 rounded-lg border border-gray-800 font-mono text-xs text-green-400 max-h-[450px] overflow-auto leading-relaxed whitespace-pre-wrap">
                                        {typeof response === "object" ? JSON.stringify(response, null, 2) : response}
                                    </pre>
                                </div>
                            )}
                        </div>
                    </div>

                </div>

                {/* Right Column: History Sidebar */}
                {showHistory && (
                    <div className="lg:col-span-4 bg-[#1a2234] border border-gray-800 rounded-xl p-4 shadow-lg h-fit space-y-4">
                        <div className="flex items-center justify-between border-b border-gray-800 pb-3">
                            <h3 className="text-xs font-bold text-gray-300 uppercase tracking-wider">Lịch sử Request</h3>
                            {history.length > 0 && (
                                <button
                                    onClick={() => setHistory([])}
                                    className="text-[11px] text-gray-500 hover:text-red-400 transition"
                                >
                                    Xóa tất cả
                                </button>
                            )}
                        </div>

                        {history.length === 0 ? (
                            <p className="text-xs text-gray-500 text-center py-8">Chưa có lịch sử request nào</p>
                        ) : (
                            <div className="space-y-2.5 max-h-[600px] overflow-y-auto pr-1">
                                {history.map((item) => (
                                    <div
                                        key={item.id}
                                        onClick={() => loadFromHistory(item)}
                                        className="p-2.5 bg-[#121824] hover:bg-[#1f293d] border border-gray-800 hover:border-indigo-500/50 rounded-lg cursor-pointer transition group"
                                    >
                                        <div className="flex items-center justify-between mb-1">
                                            <span className={`text-[10px] px-1.5 py-0.5 rounded font-bold ${getMethodColor(item.method)}`}>
                                                {item.method}
                                            </span>
                                            <div className="flex items-center gap-2">
                                                <span className={`text-[10px] font-mono ${item.statusOk ? "text-green-400" : "text-red-400"}`}>
                                                    {item.status}
                                                </span>
                                                <span className="text-[10px] text-gray-500">{item.time}ms</span>
                                            </div>
                                        </div>
                                        <div className="text-xs text-gray-300 font-mono truncate group-hover:text-indigo-300 transition">
                                            {item.url}
                                        </div>
                                        <div className="text-[10px] text-gray-500 mt-1 flex justify-end">
                                            {item.timestamp}
                                        </div>
                                    </div>
                                ))}
                            </div>
                        )}
                    </div>
                )}

            </div>
        </div>
    );
};

export default TestAPI;