#!/usr/bin/env node

/**
 * NovaIptv Agent Validator Plugin Script
 * 
 * Provides an interface for LLM coding agents to interact with AST, Gradle metrics,
 * and test reports without overflowing context windows or suffering from hallucination.
 */

const fs = require('fs');
const path = require('path');
const { execSync } = require('child_process');

const CMD = process.argv[2];
const ARG = process.argv[3];
const OPT_ARG = process.argv[4];

function printUsage() {
    console.log(`NovaIptv Agent Validator CLI
Usage:
  npx tools/agent_validator.js <command> [args...]

Commands:
  parse-tests       Parses Gradle test XML reports and outputs a compact JSON summary of failures.
  find-refs <name>  Searches codebase for exact method calls/references and provides structural context.
  verify-build      Runs critical Gradle validation tasks and captures output cleanly.
  check-deps        Maps out local dependencies for a class to prevent "missing context" hallucinations.
`);
}

function parseTests() {
    console.log("Parsing test results...");
    const testReportDir = path.join(__dirname, '../app/build/reports/tests/testDebugUnitTest/classes');
    
    if (!fs.existsSync(testReportDir)) {
        console.error(JSON.stringify({ error: "No test reports found. Run tests first." }));
        process.exit(1);
    }

    const fails = [];
    const files = fs.readdirSync(testReportDir).filter(f => f.endsWith('.html'));

    // We do a simple dirty grep of the HTML/XML to find failures without pulling a full XML parser dependency
    files.forEach(file => {
        const content = fs.readFileSync(path.join(testReportDir, file), 'utf8');
        if (content.includes('class="failures"')) {
            fails.push({ file, status: "Contains Failures - Analyze this class further" });
        }
    });

    console.log(JSON.stringify({
        status: fails.length === 0 ? "SUCCESS" : "FAILED",
        failing_classes: fails
    }, null, 2));
}

function findRefs(keyword, dir = '../app/src/main') {
    if (!keyword) {
        console.error("Missing keyword");
        process.exit(1);
    }
    const searchDir = path.resolve(__dirname, dir);
    console.log(`Searching for exact references to: ${keyword} in ${searchDir}...`);

    try {
        // Using rg (ripgrep) if available, otherwise powershell Select-String or node grep
        // We'll do a simple recursive regex match in Node to be OS agnostic
        const results = [];
        
        function walk(dir) {
            const list = fs.readFileSync ? fs.readdirSync(dir) : [];
            list.forEach(file => {
                file = path.join(dir, file);
                const stat = fs.statSync(file);
                if (stat && stat.isDirectory()) {
                    walk(file);
                } else if (file.endsWith('.kt') || file.endsWith('.java')) {
                    const content = fs.readFileSync(file, 'utf8');
                    if (content.includes(keyword)) {
                        const lines = content.split('\n');
                        lines.forEach((line, idx) => {
                            if (line.includes(keyword)) {
                                results.push({
                                    file: path.relative(path.resolve(__dirname, '..'), file),
                                    line: idx + 1,
                                    context: lines.slice(Math.max(0, idx - 1), idx + 2).map((l, i) => `${idx + i}: ${l.trim()}`)
                                });
                            }
                        });
                    }
                }
            });
        }
        
        walk(searchDir);
        
        console.log(JSON.stringify({
            keyword,
            total_found: results.length,
            matches: results
        }, null, 2));

    } catch (e) {
        console.error(e.message);
    }
}

function runVerifyBuild() {
    console.log("Triggering verification build (testDebugUnitTest lintDebug)...");
    try {
        // Run gradle in a cross-platform way
        const gradlew = process.platform === 'win32' ? 'gradlew.bat' : './gradlew';
        const cwd = path.resolve(__dirname, '..');
        const output = execSync(`${gradlew} testDebugUnitTest lintDebug --continue`, { cwd, encoding: 'utf8', stdio: ['pipe', 'pipe', 'pipe'] });
        console.log(JSON.stringify({ status: "SUCCESS", tail: output.split('\n').slice(-15) }, null, 2));
    } catch (e) {
        // Capturing the failure cleanly. e.status is the exit code.
        const stdoutLines = e.stdout ? e.stdout.split('\n') : [];
        const stderrLines = e.stderr ? e.stderr.split('\n') : [];
        console.log(JSON.stringify({ 
            status: "FAILED", 
            exit_code: e.status,
            error_tail: stdoutLines.concat(stderrLines).slice(-40).filter(l => l.trim().length > 0)
        }, null, 2));
    }
}

switch (CMD) {
    case 'parse-tests':
        parseTests();
        break;
    case 'find-refs':
        findRefs(ARG, OPT_ARG);
        break;
    case 'verify-build':
        runVerifyBuild();
        break;
    default:
        printUsage();
}
